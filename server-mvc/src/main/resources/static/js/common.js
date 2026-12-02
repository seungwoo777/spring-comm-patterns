const TERMINAL = ['COMPLETED', 'FAILED', 'CANCELLED'];

function isTerminal(snapshot) {
    return TERMINAL.includes(snapshot.status);
}

async function createJob(duration, failAt) {
    const res = await fetch(`/api/jobs?duration=${duration}&failAt=${failAt}`, { method: 'POST' });
    if (!res.ok) throw new Error(`create failed: ${res.status}`);
    return res.json();
}

async function cancelJob(id) {
    if (!id) return;
    await fetch(`/api/jobs/${id}/cancel`, { method: 'POST' });
}

function render(snapshot) {
    const bar = document.getElementById('bar');
    bar.style.width = snapshot.progress + '%';
    bar.textContent = snapshot.progress + '%';
    bar.style.background = snapshot.status === 'FAILED' ? '#ef4444'
        : snapshot.status === 'CANCELLED' ? '#9ca3af' : '#22c55e';
    document.getElementById('status').textContent = `${snapshot.status} (v${snapshot.version})`;
    document.getElementById('jobId').textContent = snapshot.id;
}

function setStat(id, value) {
    document.getElementById(id).textContent = value;
}

function log(message) {
    const el = document.getElementById('log');
    el.textContent = `[${new Date().toLocaleTimeString()}] ${message}\n` + el.textContent;
}

function clearLog() {
    document.getElementById('log').textContent = '';
}