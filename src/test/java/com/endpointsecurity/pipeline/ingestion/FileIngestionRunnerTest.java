package com.endpointsecurity.pipeline.ingestion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.endpointsecurity.pipeline.config.IngestionProperties;
import com.endpointsecurity.pipeline.domain.model.EventType;
import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import com.endpointsecurity.pipeline.pipeline.output.EventFileReader;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FileIngestionRunnerTest {

    @Mock
    private EventFileReader fileReader;

    @Mock
    private EventRouter eventRouter;

    @Mock
    private DeadLetterFileWriter deadLetterWriter;

    @Captor
    private ArgumentCaptor<List<SecurityEvent>> batchCaptor;

    @TempDir
    Path tempDir;

    private SimpleMeterRegistry meterRegistry;
    private Path dataFile;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        dataFile = tempDir.resolve("events.jsonl");
    }

    private FileIngestionRunner createRunner() {
        return new FileIngestionRunner(
                fileReader,
                eventRouter,
                deadLetterWriter,
                dataFile.toString(),
                meterRegistry,
                new IngestionProperties());
    }

    @Test
    void shouldSkipWhenFileDoesNotExist() throws Exception {
        Path nonExistent = tempDir.resolve("missing.jsonl");
        FileIngestionRunner runner = new FileIngestionRunner(
                fileReader,
                eventRouter,
                deadLetterWriter,
                nonExistent.toString(),
                meterRegistry,
                new IngestionProperties());

        runner.run();

        verify(eventRouter, never()).routeBatch(any());
    }

    @Test
    void shouldSkipWhenFileIsEmpty() throws Exception {
        Files.createFile(dataFile);

        createRunner().run();

        verify(eventRouter, never()).routeBatch(any());
    }

    @Test
    void shouldParseAndRouteEvents() throws Exception {
        Files.writeString(dataFile, "{\"event\":1}\n{\"event\":2}\n");

        SecurityEvent event1 = buildEvent("ep-1");
        SecurityEvent event2 = buildEvent("ep-2");
        when(fileReader.parseLine("{\"event\":1}")).thenReturn(event1);
        when(fileReader.parseLine("{\"event\":2}")).thenReturn(event2);

        createRunner().run();

        verify(eventRouter).routeBatch(batchCaptor.capture());
        assertEquals(2, batchCaptor.getValue().size());
    }

    @Test
    void shouldClearFileAfterIngestion() throws Exception {
        Files.writeString(dataFile, "{\"event\":1}\n");

        when(fileReader.parseLine(any())).thenReturn(buildEvent("ep-1"));

        createRunner().run();

        assertEquals(0, Files.size(dataFile));
    }

    @Test
    void shouldSkipBlankLines() throws Exception {
        Files.writeString(dataFile, "\n{\"event\":1}\n\n");

        when(fileReader.parseLine("{\"event\":1}")).thenReturn(buildEvent("ep-1"));

        createRunner().run();

        verify(fileReader, times(1)).parseLine(any());
    }

    @Test
    void shouldHandleParseErrors() throws Exception {
        Files.writeString(dataFile, "bad-line\n{\"event\":1}\n");

        when(fileReader.parseLine("bad-line")).thenThrow(new RuntimeException("parse error"));
        when(fileReader.parseLine("{\"event\":1}")).thenReturn(buildEvent("ep-1"));

        createRunner().run();

        verify(eventRouter).routeBatch(batchCaptor.capture());
        assertEquals(1, batchCaptor.getValue().size());
    }

    @Test
    void shouldIncrementFileEventsCounter() throws Exception {
        Files.writeString(dataFile, "{\"event\":1}\n{\"event\":2}\n");

        when(fileReader.parseLine(any())).thenReturn(buildEvent("ep-1"));

        createRunner().run();

        double ingested = meterRegistry.find("file.events.ingested").counter().count();
        assertEquals(2.0, ingested);
    }

    @Test
    void shouldSkipNullParsedEvents() throws Exception {
        Files.writeString(dataFile, "{\"event\":1}\n{\"event\":2}\n");

        when(fileReader.parseLine("{\"event\":1}")).thenReturn(null);
        when(fileReader.parseLine("{\"event\":2}")).thenReturn(buildEvent("ep-1"));

        createRunner().run();

        verify(eventRouter).routeBatch(batchCaptor.capture());
        assertEquals(1, batchCaptor.getValue().size());
    }

    @Test
    void shouldDeadLetterAndContinueOnRouteBatchFailure() throws Exception {
        // Two lines → each parsed into its own chunk (chunkSize=500 default, so both end up in one chunk)
        // Use chunkSize=1 to force two separate routeBatch calls
        IngestionProperties props = new IngestionProperties();
        props.setMaxBatchSize(1);
        FileIngestionRunner runner = new FileIngestionRunner(
                fileReader, eventRouter, deadLetterWriter, dataFile.toString(), meterRegistry, props);

        Files.writeString(dataFile, "{\"event\":1}\n{\"event\":2}\n");

        SecurityEvent event1 = buildEvent("ep-1");
        SecurityEvent event2 = buildEvent("ep-2");
        when(fileReader.parseLine("{\"event\":1}")).thenReturn(event1);
        when(fileReader.parseLine("{\"event\":2}")).thenReturn(event2);

        // First routeBatch throws, second succeeds
        doThrow(new RuntimeException("DB down")).doNothing().when(eventRouter).routeBatch(any());

        runner.run();

        // First chunk was dead-lettered
        verify(deadLetterWriter).write(batchCaptor.capture());
        assertEquals(1, batchCaptor.getValue().size());

        // Second chunk was routed successfully
        verify(eventRouter, times(2)).routeBatch(any());

        // File NOT cleared because there were route errors
        assertTrue(Files.size(dataFile) > 0, "File should not be cleared when route errors occurred");
    }

    @Test
    void shouldNotClearFileOnRouteError() throws Exception {
        Files.writeString(dataFile, "{\"event\":1}\n");

        when(fileReader.parseLine(any())).thenReturn(buildEvent("ep-1"));
        doThrow(new RuntimeException("DB down")).when(eventRouter).routeBatch(any());

        createRunner().run();

        assertTrue(Files.size(dataFile) > 0, "File should not be cleared when route errors occurred");
        verify(deadLetterWriter).write(any());
    }

    private SecurityEvent buildEvent(String endpointId) {
        return SecurityEvent.builder()
                .endpointId(endpointId)
                .eventType(EventType.PROCESS_START)
                .userId("user-1")
                .processName("chrome.exe")
                .isAlert(false)
                .build();
    }
}
