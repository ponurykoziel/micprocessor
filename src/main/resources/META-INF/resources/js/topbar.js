(function() {
    var muted = false;
    var running = false;
    var BROWSER_DEVICE = 'Browser (Web Audio API)';
    var MAX_HOLD = 8;
    var maxHold = {
        'in-peak':  { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 },
        'in-rms':   { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 },
        'in-lufs':  { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 },
        'out-peak': { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 },
        'out-rms':  { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 },
        'out-lufs': { buf: new Array(MAX_HOLD).fill(-Infinity), idx: 0 }
    };

    function pushMaxHold(key, db) {
        var h = maxHold[key];
        if (!h) return;
        h.buf[h.idx] = db == null ? -Infinity : db;
        h.idx = (h.idx + 1) % MAX_HOLD;
    }

    function post(path, data) {
        var body = new URLSearchParams();
        for (var k in data) { body.append(k, data[k]); }
        return fetch(path, { method: 'POST', headers: { 'Content-Type': 'application/x-www-form-urlencoded' }, body: body })
            .then(function(r) { if (!r.ok) throw new Error('HTTP ' + r.status); return r.json(); });
    }

    function dbToPct(db) {
        if (db == null) return 0;
        return Math.max(0, Math.min(100, (db + 60) / 72 * 100));
    }

    function meterColor(db) {
        if (db == null) return '#22c55e';
        if (db > 0)  return '#ef4444';
        if (db > -6) return '#eab308';
        return '#22c55e';
    }

    function formatDb(db) {
        if (db == null) return '—';
        if (db <= -60) return '-∞';
        return db.toFixed(1);
    }

    function updateMeter(key, db) {
        var pct = dbToPct(db);
        var fillEl = document.getElementById('meter-' + key);
        var valEl = document.getElementById('meter-' + key + '-val');
        if (fillEl) {
            fillEl.style.width = pct + '%';
            fillEl.style.background = meterColor(db);
        }
        if (valEl) {
            valEl.textContent = formatDb(db);
            valEl.style.color = meterColor(db);
        }
    }

    // ── Devices ──────────────────────────────────────────

    window.populateDevices = function() {
        document.getElementById('input-device').innerHTML = '<option value="">Scanning…</option>';
        document.getElementById('output-device').innerHTML = '<option value="">Scanning…</option>';

        fetch('/api/audio/devices')
            .then(function(r) { return r.json(); })
            .then(function(data) {
                var inputSel = document.getElementById('input-device');
                var outputSel = document.getElementById('output-device');
                var prevIn = inputSel.value;
                var prevOut = outputSel.value;

                inputSel.innerHTML = '<option value="">Default</option>';
                outputSel.innerHTML = '<option value="">Default</option>';

                (data.inputs || []).forEach(function(d) {
                    var opt = document.createElement('option');
                    opt.value = d.name;
                    opt.textContent = d.description || d.name;
                    if (d.name === prevIn) opt.selected = true;
                    inputSel.appendChild(opt);
                });
                (data.outputs || []).forEach(function(d) {
                    var opt = document.createElement('option');
                    opt.value = d.name;
                    opt.textContent = d.description || d.name;
                    if (d.name === prevOut) opt.selected = true;
                    outputSel.appendChild(opt);
                });
            }).catch(function() {});
    };

    // ── Pipeline ─────────────────────────────────────────

    window.startPipeline = function() {
        var inputName = document.getElementById('input-device').value || '';
        var outputName = document.getElementById('output-device').value || '';

        // Auto-request browser permissions when a browser device is selected.
        // startWebAudio is defined in serverLive.html; it's a no-op on other pages.
        var inputIsBrowser = (inputName === BROWSER_DEVICE);
        var outputIsBrowser = (outputName === BROWSER_DEVICE);
        if ((inputIsBrowser || outputIsBrowser) && typeof window.startWebAudio === 'function') {
            var direction;
            if (inputIsBrowser && outputIsBrowser) {
                direction = 'both';
            } else if (inputIsBrowser) {
                direction = 'input';
            } else {
                direction = 'output';
            }
            window.startWebAudio(direction);
        }

        post('/api/audio/start', { inputName: inputName, outputName: outputName }).then(function(data) {
            if (data.status === 'started' || data.status === 'already-running') {
                setRunningState(true);
            }
        }).catch(function() {});
    };

    window.stopPipeline = function() {
        post('/api/audio/stop', {}).then(function() {
            setRunningState(false);
        }).catch(function() {});
    };

    function setRunningState(isRunning) {
        running = isRunning;
        var startBtn = document.getElementById('btn-start');
        var stopBtn = document.getElementById('btn-stop');
        var scanBtn = document.getElementById('btn-scan');
        if (isRunning) {
            // Start: gray/muted, Stop: red
            startBtn.disabled = true;
            startBtn.className = 'btn btn-primary';
            stopBtn.disabled = false;
            stopBtn.className = 'btn btn-danger';
            if (scanBtn) { scanBtn.disabled = true; }
        } else {
            // Start: gold/amber, Stop: gray/muted
            startBtn.disabled = false;
            startBtn.className = 'btn btn-warning';
            stopBtn.disabled = true;
            stopBtn.className = 'btn btn-primary';
            if (scanBtn) { scanBtn.disabled = false; }
        }
    }

    function toggleMute() {
        muted = !muted;
        post('/api/audio/mute', { muted: muted }).then(function() {
            updateMuteButton();
        }).catch(function() {});
    }

    function updateMuteButton() {
        var btn = document.getElementById('btn-mute');
        if (muted) {
            btn.textContent = '🔊 Unmute';
            btn.className = 'btn btn-warning btn-small';
        } else {
            btn.textContent = '🔇 Mute';
            btn.className = 'btn btn-primary btn-small';
        }
    }

    function setVolume(val) {
        post('/api/audio/volume', { value: val }).catch(function() {});
    }

    // ── Status polling ────────────────────────────────────

    function refreshStatus() {
        fetch('/api/audio/status').then(function(r) { return r.json(); }).then(function(d) {
            document.getElementById('status-format').textContent = d.format || '—';
            if (d.running) setRunningState(true);

            pushMaxHold('in-peak',  d.inputPeakDb);
            pushMaxHold('in-rms',   d.inputRmsDb);
            pushMaxHold('in-lufs',  d.inputLufs);
            pushMaxHold('out-peak', d.outputPeakDb);
            pushMaxHold('out-rms',  d.outputRmsDb);
            pushMaxHold('out-lufs', d.outputLufs);

            updateMeter('in-peak',  d.inputPeakDb);
            updateMeter('in-rms',   d.inputRmsDb);
            updateMeter('in-lufs',  d.inputLufs);
            updateMeter('out-peak', d.outputPeakDb);
            updateMeter('out-rms',  d.outputRmsDb);
            updateMeter('out-lufs', d.outputLufs);

            document.getElementById('clip-in').style.display = d.inputClipping ? 'inline' : 'none';
            document.getElementById('clip-out').style.display = d.outputClipping ? 'inline' : 'none';
        }).catch(function() {});
    }

    // ── Event wiring ──────────────────────────────────────

    document.getElementById('btn-scan').addEventListener('click', populateDevices);
    document.getElementById('btn-start').addEventListener('click', startPipeline);
    document.getElementById('btn-stop').addEventListener('click', stopPipeline);
    document.getElementById('btn-mute').addEventListener('click', toggleMute);
    document.getElementById('volume').addEventListener('input', function() {
        document.getElementById('volume-val').textContent = this.value + '%';
        setVolume(this.value);
    });

    // Combobox change → auto-stop (changing devices while running is undefined)
    document.getElementById('input-device').addEventListener('change', function() {
        if (running) { stopPipeline(); }
    });
    document.getElementById('output-device').addEventListener('change', function() {
        if (running) { stopPipeline(); }
    });

    // ── Init ──────────────────────────────────────────────

    setInterval(refreshStatus, 500);
    populateDevices();
})();
