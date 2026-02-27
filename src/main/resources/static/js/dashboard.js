(() => {
    const state = {
        eventCount: 0,
        alertCount: 0,
        endpoints: new Set(),
        highestScore: 0
    };

    const $ = id => document.getElementById(id);

    function addFeedItem(feed, html, isAlert) {
        const div = document.createElement('div');
        div.className = 'feed-item' + (isAlert ? ' alert' : '');
        div.innerHTML = html;
        feed.prepend(div);
        // Keep feed manageable
        while (feed.children.length > 100) {
            feed.removeChild(feed.lastChild);
        }
    }

    function updateStats() {
        $('event-count').textContent = state.eventCount.toLocaleString();
        $('alert-count').textContent = state.alertCount.toLocaleString();
        $('endpoint-count').textContent = state.endpoints.size;
        $('highest-score').textContent = state.highestScore > 0 ? state.highestScore : '-';
    }

    function formatTime(ts) {
        return new Date(ts).toLocaleTimeString();
    }

    function connect() {
        const statusEl = $('connection-status');
        const eventSource = new EventSource('/api/v1/stream');

        eventSource.onopen = () => {
            statusEl.textContent = 'Connected';
            statusEl.className = 'status-connected';
        };

        eventSource.addEventListener('event', (e) => {
            const data = JSON.parse(e.data);
            state.eventCount++;
            state.endpoints.add(data.endpointId);

            const html = `<span class="time">${formatTime(data.timestamp)}</span> `
                + `<span class="endpoint">${data.endpointId.substring(0, 8)}</span> `
                + `<span class="process">${data.processName}</span> `
                + `${data.eventType}`;
            addFeedItem($('event-feed'), html, false);
            updateStats();
        });

        eventSource.addEventListener('alert', (e) => {
            const data = JSON.parse(e.data);
            state.eventCount++;
            state.alertCount++;
            state.endpoints.add(data.endpointId);
            if (data.alertScore > state.highestScore) state.highestScore = data.alertScore;

            const html = `<span class="time">${formatTime(data.timestamp)}</span> `
                + `<span class="endpoint">${data.endpointId.substring(0, 8)}</span> `
                + `<span class="score">[${data.alertScore}]</span> `
                + `<span class="process">${data.processName}</span> `
                + `<span class="reason">${data.alertReason || ''}</span>`;
            addFeedItem($('alert-feed'), html, true);
            addFeedItem($('event-feed'), html, true);
            updateStats();
        });

        eventSource.onerror = () => {
            statusEl.textContent = 'Disconnected (retrying...)';
            statusEl.className = 'status-disconnected';
        };
    }

    // The SSE endpoint requires auth, so we'll show a helpful message
    // and attempt to connect (it'll work if the stream endpoint is open)
    connect();
})();
