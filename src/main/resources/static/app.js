const els = {
    topic: document.getElementById('topicInput'),
    style: document.getElementById('styleInput'),
    start: document.getElementById('startBtn'),
    stop: document.getElementById('stopBtn'),
    clear: document.getElementById('clearBtn'),
    status: document.getElementById('status'),
    eventCount: document.getElementById('eventCount'),
    taskId: document.getElementById('taskIdLabel'),
    phases: document.getElementById('phaseList'),
    title: document.getElementById('titleStream'),
    outline: document.getElementById('outlineStream'),
    content: document.getElementById('contentStream'),
    imageAnalyze: document.getElementById('imageAnalyzeStream'),
    merge: document.getElementById('mergeStream'),
    result: document.getElementById('resultPreview')
};

let abortController = null;
let eventCount = 0;
let mergeBuffer = '';
let previewTimer = null;

els.start.addEventListener('click', startStream);
els.stop.addEventListener('click', stopStream);
els.clear.addEventListener('click', resetOutput);

async function startStream() {
    const topic = els.topic.value.trim();
    const style = els.style.value.trim();
    if (!topic) {
        setStatus('选题不能为空', 'error');
        return;
    }

    resetOutput();
    abortController = new AbortController();
    setRunning(true);
    setStatus('生成中', 'running');

    try {
        const response = await fetch('/api/articles/create/stream', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ topic, style }),
            signal: abortController.signal
        });

        if (!response.ok || !response.body) {
            throw new Error(`请求失败：${response.status}`);
        }

        await readSseStream(response.body);
        setStatus('完成', '');
    } catch (error) {
        if (error.name === 'AbortError') {
            setStatus('已停止', '');
            return;
        }
        setStatus('失败', 'error');
        appendText(els.merge, `\n[ERROR] ${error.message}`);
    } finally {
        setRunning(false);
        abortController = null;
    }
}

function stopStream() {
    if (abortController) {
        abortController.abort();
    }
}

async function readSseStream(body) {
    const reader = body.getReader();
    const decoder = new TextDecoder('utf-8');
    let buffer = '';

    while (true) {
        const { value, done } = await reader.read();
        if (done) {
            break;
        }

        buffer += decoder.decode(value, { stream: true });
        const blocks = buffer.split(/\n\n/);
        buffer = blocks.pop() || '';

        for (const block of blocks) {
            handleSseBlock(block);
        }
    }

    if (buffer.trim()) {
        handleSseBlock(buffer);
    }
}

function handleSseBlock(block) {
    const lines = block.split(/\n/);
    let eventName = 'message';
    const dataLines = [];

    for (const line of lines) {
        if (line.startsWith('event:')) {
            eventName = line.slice(6).trim();
        } else if (line.startsWith('data:')) {
            dataLines.push(line.slice(5));
        }
    }

    const data = dataLines.join('\n');
    if (!data) {
        return;
    }

    eventCount += 1;
    els.eventCount.textContent = `${eventCount} events`;

    switch (eventName) {
        case 'title_stream':
            appendText(els.title, data);
            break;
        case 'outline_stream':
            appendText(els.outline, data);
            break;
        case 'content':
            appendText(els.content, data);
            break;
        case 'image_analyze_stream':
            appendText(els.imageAnalyze, data);
            break;
        case 'merge_stream':
            appendText(els.merge, data);
            mergeBuffer += data;
            schedulePreviewRender();
            break;
        case 'phase':
            handlePhase(data);
            break;
        case 'complete':
            handleComplete(data);
            break;
        case 'error':
            setStatus('失败', 'error');
            appendText(els.merge, `\n[ERROR] ${data}`);
            break;
        default:
            appendText(els.merge, data);
    }
}

function handlePhase(data) {
    const payload = parseJson(data);
    if (!payload) {
        return;
    }

    els.taskId.textContent = payload.taskId || '任务执行中';
    const chip = document.createElement('span');
    chip.className = 'phase-chip';
    chip.textContent = payload.phase || payload.message || 'phase';
    els.phases.appendChild(chip);
    els.phases.scrollLeft = els.phases.scrollWidth;
}

function handleComplete(data) {
    const payload = parseJson(data);
    if (!payload) {
        renderPreview(data);
        return;
    }

    const content = payload.fullContent || mergeBuffer || payload.content || JSON.stringify(payload, null, 2);
    renderPreview(content);
}

function appendText(target, text) {
    target.textContent += text;
    target.scrollTop = target.scrollHeight;
}

function parseJson(text) {
    try {
        return JSON.parse(text);
    } catch {
        return null;
    }
}

function renderMarkdown(markdown) {
    const normalized = normalizeMarkdown(markdown);
    const escaped = escapeHtml(normalized);
    const lines = escaped.split('\n');
    const html = [];

    for (const line of lines) {
        const trimmed = line.trim();
        if (trimmed.startsWith('![')) {
            const match = trimmed.match(/^!\[([^\]]*)]\(([^)]+)\)$/);
            if (match) {
                html.push(`<img src="${match[2]}" alt="${match[1]}">`);
            }
        } else if (trimmed.startsWith('# ')) {
            html.push(`<h1>${trimmed.slice(2)}</h1>`);
        } else if (trimmed.startsWith('###')) {
            html.push(`<h3>${trimmed.replace(/^#+\s*/, '')}</h3>`);
        } else if (trimmed.startsWith('##')) {
            html.push(`<h2>${trimmed.replace(/^#+\s*/, '')}</h2>`);
        } else if (trimmed.startsWith('*') && trimmed.endsWith('*') && trimmed.length > 2) {
            html.push(`<em>${renderInlineMarkdown(trimmed.slice(1, -1))}</em>`);
        } else if (trimmed === '---') {
            html.push('<hr>');
        } else if (trimmed) {
            html.push(`<p>${renderInlineMarkdown(trimmed)}</p>`);
        }
    }

    return html.join('');
}

function normalizeMarkdown(markdown) {
    return markdown
        .replace(/!\[([^\]]*)]\s*\n+\s*\((https?:\/\/[^)\s]+)\)/g, '![$1]($2)')
        .replace(/\n{3,}/g, '\n\n');
}

function renderInlineMarkdown(text) {
    return text
        .replace(/\*\*(.*?)\*\*/g, '<strong>$1</strong>')
        .replace(/\*([^*]+)\*/g, '<em>$1</em>');
}

function schedulePreviewRender() {
    if (previewTimer) {
        return;
    }

    previewTimer = setTimeout(() => {
        previewTimer = null;
        renderPreview(mergeBuffer);
    }, 300);
}

function renderPreview(markdown) {
    els.result.innerHTML = renderMarkdown(markdown);
    els.result.classList.remove('empty');
    els.result.scrollTop = els.result.scrollHeight;
}

function escapeHtml(value) {
    return value
        .replaceAll('&', '&amp;')
        .replaceAll('<', '&lt;')
        .replaceAll('>', '&gt;')
        .replaceAll('"', '&quot;')
        .replaceAll("'", '&#039;');
}

function resetOutput() {
    mergeBuffer = '';
    if (previewTimer) {
        clearTimeout(previewTimer);
        previewTimer = null;
    }
    eventCount = 0;
    els.eventCount.textContent = '0 events';
    els.taskId.textContent = '未创建任务';
    els.phases.innerHTML = '';
    els.title.textContent = '';
    els.outline.textContent = '';
    els.content.textContent = '';
    els.imageAnalyze.textContent = '';
    els.merge.textContent = '';
    els.result.textContent = '等待生成完成';
    els.result.classList.add('empty');
}

function setRunning(running) {
    els.start.disabled = running;
    els.stop.disabled = !running;
}

function setStatus(text, className) {
    els.status.textContent = text;
    els.status.className = className ? `status ${className}` : 'status';
}
