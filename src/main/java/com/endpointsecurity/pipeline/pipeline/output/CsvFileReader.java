package com.endpointsecurity.pipeline.pipeline.output;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.pipeline.output-format", havingValue = "csv")
@Profile({"ingest", "default"})
public class CsvFileReader implements EventFileReader {

    private static final char QUOTE = '"';
    private static final char COMMA = ',';

    private final SecurityEventRecordMapper mapper;

    public CsvFileReader(SecurityEventRecordMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public SecurityEvent parseLine(String line) {
        if (line.startsWith("event_id,")) {
            return null; // Skip header row
        }

        List<String> values = parseCsvLine(line);
        String[] columns = CsvFileWriter.COLUMNS;

        Map<String, String> fields = new LinkedHashMap<>();
        for (int i = 0; i < columns.length && i < values.size(); i++) {
            String val = values.get(i);
            if (val != null && !val.isEmpty()) {
                fields.put(columns[i], val);
            }
        }

        return mapper.fromRecord(fields);
    }

    @Override
    public String formatName() {
        return "csv";
    }

    static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        int index = 0;

        while (index < line.length()) {
            char c = line.charAt(index);

            switch (c) {
                case QUOTE -> index = parseQuotedField(line, index + 1, current);
                case COMMA -> {
                    result.add(current.toString());
                    current.setLength(0);
                    index++;
                }
                default -> {
                    current.append(c);
                    index++;
                }
            }
        }
        result.add(current.toString());

        return result;
    }

    private static int parseQuotedField(String line, int start, StringBuilder current) {
        int index = start;
        while (index < line.length()) {
            char c = line.charAt(index);
            if (c == QUOTE) {
                if (index + 1 < line.length() && line.charAt(index + 1) == QUOTE) {
                    current.append(QUOTE);
                    index += 2;
                } else {
                    return index + 1;
                }
            } else {
                current.append(c);
                index++;
            }
        }
        return index;
    }
}
