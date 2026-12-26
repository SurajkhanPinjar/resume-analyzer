'use strict';
const el = id => document.getElementById(id);
const node = (tag, text) => {
    const item = document.createElement(tag);
    if (text != null) item.textContent = text;
    return item;
};
let files = [], results = [], visible = [];
function status(message, error = false) {
    el('status').textContent = message;
    el('status').classList.toggle('error', error);
}
function invalidate() {
    results = visible = [];
    el('rows').replaceChildren();
    el('results').hidden = true;
    status('');
}
function updateFiles(next) {
    invalidate();
    files = next;
    el('files').value = '';
    el('count').textContent = files.length ? files.length + (files.length === 1 ? ' file selected' : ' files selected') : 'No files selected';
    el('clear').hidden = !files.length;
    el('queue').replaceChildren(...files.map((file, i) => {
        const row = node('div'), remove = node('button','Remove');
        row.className = 'file';
        remove.type = 'button';
        remove.setAttribute('aria-label', 'Remove ' + file.name);
        remove.onclick = () => updateFiles(files.filter((_, n) => n !== i));
        row.append(node('span',file.name),remove);
        return row;
    }));
}
function add(list) {
    if (el('inputs').disabled || !list.length) return;
    const next = [...files];
    for (const f of list) {
        if (!next.some(x => x.name === f.name && x.lastModified === f.lastModified && x.size === f.size)) next.push(f);
    }
    el('files').value = '';
    if (!next.every(f => /\.pdf$/i.test(f.name)) && !(next.length === 1 && /\.zip$/i.test(next[0].name)))
        return status('Choose only PDFs or clear the list and add a single ZIP.',true);
    updateFiles(next);
}
el('clear').onclick = () => updateFiles([]);
el('files').onchange = e => add([...e.target.files]);
el('drop').ondragover = e => { e.preventDefault(); el('drop').classList.add('over'); };
el('drop').ondragleave = () => el('drop').classList.remove('over');
el('drop').ondrop = e => {
    e.preventDefault();
    el('drop').classList.remove('over');
    add(e.dataTransfer.files);
};
function refresh() {
    invalidate();
    el('paste').hidden = el('review').elements.source.value !== 'text';
    el('attach').hidden = !el('paste').hidden;
    el('pct').value = el('confidence').value + '%';
    el('chars').textContent = el('jd').value.length + ' characters';
}
el('review').oninput = refresh;
el('example').onclick = () => {
    if (el('jd').value.trim() && !confirm('Replace your job description with an example?')) return;
    el('jd').value = 'Senior Java backend engineer\n- Java 17 and Spring Boot\n- Kafka and distributed systems\n- PostgreSQL and Redis\n- REST APIs and automated testing';
    refresh();
};
refresh();

async function post(body, headers = {}) {
    const response = await fetch('/upload', { method:'POST', headers:{'X-Resume-Review':'1', ...headers}, body });
    if (response.redirected || [401,403].includes(response.status)) throw Error('Session expired. Log in again.');
    if (!response.ok) throw Error(response.status === 413 ? 'Upload too large. Try a smaller batch.' : 'Request failed. Check the files and try again.');
    return response;
}
el('review').onsubmit = async event => {
    event.preventDefault();
    if (el('inputs').disabled) return;
    invalidate();
    if (!files.length) return status('Add at least one PDF or a ZIP file.',true);
    el('inputs').disabled = true;
    let timer;
    try {
        let jd = el('jd').value;
        if (el('paste').hidden) {
            const txt = el('txt').files[0];
            if (!txt || !/\.txt$/i.test(txt.name)) throw Error('Choose a TXT file for the job description.');
            jd = await txt.text();
        }
        if (!jd.trim()) throw Error('Add a job description.');
        const body = new FormData();
        files.forEach(file => body.append('files',file));
        body.append('jd',jd.trim());
        body.append('confidence',String(Number(el('confidence').value)/100));
        const start = Date.now();
        const tick = () => status('Analyzing resumes… ' + Math.floor((Date.now()-start)/1000) + 's elapsed. Keep this tab open.');
        tick();
        timer = setInterval(tick,1000);
        const data = await (await post(body)).json();
        if (!Array.isArray(data.results)) throw Error('No review returned. Try again.');
        results = data.results;
        el('find').value = '';
        el('sort').value = 'overallScore';
        el('results').hidden = false;
        status(results.length ? 'Review complete · ' + results.length + ' results' : 'No results. Try lowering the confidence threshold.');
        render();
        el('results').focus();
    } catch (e) { status(e.message,true); }
    finally { clearInterval(timer); el('inputs').disabled = false; }
};
function candidate(c,index) {
    const detail = node('details'), summary = node('summary');
    const failed = c.recommendation === 'Unable to evaluate';
    summary.append(node('b',c.name || c.candidateId || 'Unnamed candidate'),
        node('span',failed ? 'Review manually' : 'Match ' + (c.overallScore ?? '–') + '/100'),
        node('small','Confidence ' + Math.round((c.confidence || 0)*100) + '%'));
    detail.append(summary,node('p',[c.email,c.phone].filter(Boolean).join(' · ')));
    if (c.recommendation) detail.append(node('p',c.recommendation));
    for (const [title,items] of [['Strengths',c.strengths],['To verify',c.gaps]]) {
        if (!items?.length) continue;
        const list = node('ul');
        items.forEach(item => list.append(node('li',item)));
        detail.append(node('h3',title),list);
    }
    if (c.evidence?.length) {
        const sources = node('details');
        sources.append(node('summary','Resume passages (' + c.evidence.length + ')'));
        for (const passage of c.evidence) {
            const quote = node('blockquote');
            quote.append(node('strong',passage.id + ' · ' + passage.section),node('br'),node('span',passage.text));
            sources.append(quote);
        }
        detail.append(sources);
    }
    detail.open = index === 0;
    return detail;
}
function render() {
    const term = el('find').value.toLowerCase().trim(), key = el('sort').value;
    visible = results.filter(c => [c.name,c.email,c.candidateId].join(' ').toLowerCase().includes(term));
    visible.sort((a,b) => key === 'name' ? (a.name || '').localeCompare(b.name || '') : b[key]-a[key]);
    el('rows').replaceChildren(...visible.map(candidate));
    if (!visible.length && results.length) el('rows').append(node('p','No matching candidates.'));
    el('excel').disabled = !visible.length;
    el('excel').textContent = 'Export Excel (' + visible.length + ') ↓';
}
el('find').oninput = render;
el('sort').onchange = render;
el('excel').onclick = async () => {
    el('excel').disabled = true;
    try {
        const response = await post(JSON.stringify({results:visible.map(({evidence,...rest}) => rest)}),{'Content-Type':'application/json'});
        const link = node('a');
        link.href = URL.createObjectURL(await response.blob());
        link.download = 'ranked_candidates.xlsx';
        link.click();
        setTimeout(() => URL.revokeObjectURL(link.href),30000);
    } catch (e) { status(e.message,true); }
    finally { el('excel').disabled = !visible.length; }
};
