const state = {
    overview: null,
    activeTab: 'applicant',
    currentApplicant: null,
    applicantQueries: [],
    selectedDepartmentId: null,
    statusFilter: 'ALL',
    searchTerm: ''
};

document.addEventListener('DOMContentLoaded', () => {
    bindEvents();
    loadOverview();
});

function bindEvents() {
    // Portal tabs
    document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.addEventListener('click', () => switchTab(btn.dataset.tab));
    });

    // Reload queues button
    document.getElementById('reloadQueuesBtn').addEventListener('click', async () => {
        const res = await postForm('/api/queues/reload', {});
        if (res.success) {
            showToast(res.message, 'success');
            await loadOverview();
        }
    });

    // Auth mode toggle (Sign In / Register)
    document.querySelectorAll('#authModeToggle .seg-btn').forEach(btn => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('#authModeToggle .seg-btn').forEach(b => b.classList.remove('active'));
            btn.classList.add('active');
            const isLogin = btn.dataset.auth === 'login';
            document.getElementById('loginApplicantForm').classList.toggle('hidden', !isLogin);
            document.getElementById('registerApplicantForm').classList.toggle('hidden', isLogin);
        });
    });

    // Applicant Sign In / Lookup
    document.getElementById('loginApplicantForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const lookup = document.getElementById('lookupInput').value.trim();
        await signInApplicant(lookup);
    });

    // Applicant Register
    document.getElementById('registerApplicantForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const res = await postForm('/api/applicants/register', {
            name: document.getElementById('regName').value,
            email: document.getElementById('regEmail').value,
            phone: document.getElementById('regPhone').value,
            address: document.getElementById('regAddress').value
        });
        if (res.success) {
            showToast(res.message, 'success');
            e.target.reset();
            state.currentApplicant = res.applicant;
            await refreshApplicantQueries();
            await loadOverview();
        }
    });

    // Switch Applicant Account
    document.getElementById('logoutApplicantBtn').addEventListener('click', () => {
        state.currentApplicant = null;
        state.applicantQueries = [];
        renderApplicantSection();
    });

    // File New RTI Query
    document.getElementById('createQueryForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        if (!state.currentApplicant) return;
        const res = await postForm('/api/queries/create', {
            applicantId: state.currentApplicant.id,
            departmentId: document.getElementById('queryDepartmentSelect').value,
            subject: document.getElementById('querySubject').value,
            description: document.getElementById('queryDescription').value
        });
        if (res.success) {
            showToast(res.message, 'success');
            e.target.reset();
            await refreshApplicantQueries();
            await loadOverview();
        }
    });

    // Process Next Query (Dequeue)
    document.getElementById('processNextBtn').addEventListener('click', async () => {
        if (!state.selectedDepartmentId) return;
        const res = await postForm('/api/departments/process-next', {
            departmentId: state.selectedDepartmentId
        });
        if (res.success) {
            showToast(res.message, 'success');
            await loadOverview();
        }
    });

    // Admin Add Department
    document.getElementById('addDepartmentForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const res = await postForm('/api/departments/add', {
            name: document.getElementById('newDeptName').value,
            officerName: document.getElementById('newDeptOfficer').value
        });
        if (res.success) {
            showToast(res.message, 'success');
            e.target.reset();
            await loadOverview();
        }
    });

    // Admin Assign Officer
    document.getElementById('assignOfficerForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const res = await postForm('/api/departments/assign-officer', {
            departmentId: document.getElementById('assignDeptSelect').value,
            officerName: document.getElementById('assignOfficerName').value
        });
        if (res.success) {
            showToast(res.message, 'success');
            e.target.reset();
            await loadOverview();
        }
    });

    // Admin Search & Filters
    document.getElementById('adminSearchInput').addEventListener('input', (e) => {
        state.searchTerm = e.target.value.trim().toLowerCase();
        renderAdminSection();
    });

    document.querySelectorAll('#statusFilterPills .filter-pill').forEach(pill => {
        pill.addEventListener('click', () => {
            document.querySelectorAll('#statusFilterPills .filter-pill').forEach(p => p.classList.remove('active'));
            pill.classList.add('active');
            state.statusFilter = pill.dataset.status;
            renderAdminSection();
        });
    });

    // Modal close
    document.getElementById('closeModalBtn').addEventListener('click', closeModal);
    document.getElementById('detailModal').addEventListener('click', (e) => {
        if (e.target.id === 'detailModal') closeModal();
    });
}

function switchTab(tabName) {
    state.activeTab = tabName;
    document.querySelectorAll('.tab-btn').forEach(b => b.classList.toggle('active', b.dataset.tab === tabName));
    document.querySelectorAll('.tab-panel').forEach(p => p.classList.toggle('active', p.id === `tab-${tabName}`));
}

async function loadOverview() {
    try {
        const res = await fetch('/api/overview');
        const data = await res.json();
        if (!data.success) {
            showToast(data.message || 'Failed to load data.', 'error');
            return;
        }
        state.overview = data;

        if (state.selectedDepartmentId === null && data.departments.length > 0) {
            state.selectedDepartmentId = data.departments[0].id;
        }

        if (state.currentApplicant) {
            await refreshApplicantQueries();
        }

        renderStats();
        renderApplicantSection();
        renderDepartmentSection();
        renderAdminSection();
    } catch (err) {
        showToast('Unable to reach server: ' + err.message, 'error');
    }
}

async function signInApplicant(lookup) {
    const res = await postForm('/api/applicants/login', { lookup });
    if (res.success) {
        state.currentApplicant = res.applicant;
        state.applicantQueries = res.queries || [];
        showToast(`Signed in as ${res.applicant.name}`, 'success');
        renderApplicantSection();
    }
}

async function refreshApplicantQueries() {
    if (!state.currentApplicant) return;
    const res = await fetch(`/api/applicants/queries?applicantId=${encodeURIComponent(state.currentApplicant.id)}`);
    const data = await res.json();
    if (data.success) {
        state.currentApplicant = data.applicant;
        state.applicantQueries = data.queries || [];
    }
}

function renderStats() {
    const s = state.overview.stats;
    document.getElementById('statTotal').textContent = s.totalQueries;
    document.getElementById('statPending').textContent = s.pending;
    document.getElementById('statInProgress').textContent = s.inProgress;
    document.getElementById('statResponded').textContent = s.responded;
}

function renderApplicantSection() {
    const data = state.overview;
    if (!data) return;

    // Quick Demo Sign-In Pills
    const pillsContainer = document.getElementById('quickApplicantPills');
    pillsContainer.innerHTML = data.applicants.map(a =>
        `<button type="button" class="demo-pill" data-id="${a.id}">${esc(a.name)} (#${a.id})</button>`
    ).join('');
    pillsContainer.querySelectorAll('.demo-pill').forEach(btn => {
        btn.addEventListener('click', () => signInApplicant(btn.dataset.id));
    });

    // Department dropdown for filing query
    const deptSelect = document.getElementById('queryDepartmentSelect');
    const prevVal = deptSelect.value;
    deptSelect.innerHTML = data.departments.map(d =>
        `<option value="${d.id}">${esc(d.name)} (Pending Queue: ${d.queueSize})</option>`
    ).join('');
    if (prevVal) deptSelect.value = prevVal;

    const isSignedIn = Boolean(state.currentApplicant);
    document.getElementById('activeApplicantBanner').classList.toggle('hidden', !isSignedIn);
    document.getElementById('authModeToggle').classList.toggle('hidden', isSignedIn);
    document.getElementById('loginApplicantForm').classList.toggle('hidden', isSignedIn);
    document.getElementById('registerApplicantForm').classList.toggle('hidden', true);

    document.getElementById('fileQueryPrompt').classList.toggle('hidden', isSignedIn);
    document.getElementById('createQueryForm').classList.toggle('hidden', !isSignedIn);

    const listEl = document.getElementById('myQueriesList');
    const countEl = document.getElementById('myQueryCount');

    if (!isSignedIn) {
        const activeAuthBtn = document.querySelector('#authModeToggle .seg-btn.active');
        const isLoginMode = !activeAuthBtn || activeAuthBtn.dataset.auth === 'login';
        document.getElementById('loginApplicantForm').classList.toggle('hidden', !isLoginMode);
        document.getElementById('registerApplicantForm').classList.toggle('hidden', isLoginMode);
        countEl.textContent = '0 applications';
        listEl.innerHTML = '<div class="empty-state">Sign in to view your submitted RTI applications and responses.</div>';
        return;
    }

    const app = state.currentApplicant;
    document.getElementById('activeApplicantName').textContent = `${app.name} (ID #${app.id})`;
    document.getElementById('activeApplicantMeta').textContent = `${app.email} • ${app.phone} • ${app.address}`;

    const queries = state.applicantQueries;
    countEl.textContent = `${queries.length} application${queries.length === 1 ? '' : 's'}`;

    if (queries.length === 0) {
        listEl.innerHTML = '<div class="empty-state">You have not filed any RTI applications yet.</div>';
        return;
    }

    listEl.innerHTML = queries.map(q => `
        <article class="query-item">
            <div class="query-item-top">
                <h3>#${q.id} &mdash; ${esc(q.subject)}</h3>
                ${statusBadge(q.status)}
            </div>
            <div class="query-meta">
                Department: <strong>${esc(q.departmentName)}</strong> &bull; Filed: ${esc(q.dateFiled)}
            </div>
            <p class="query-desc">${esc(q.description)}</p>
            ${q.response ? `
                <div class="response-box">
                    <div class="response-box-title">Official Response (#${q.response.responseId} on ${esc(q.response.responseDate)})</div>
                    <div>${esc(q.response.responseText)}</div>
                </div>
            ` : ''}
        </article>
    `).join('');
}

function renderDepartmentSection() {
    const data = state.overview;
    if (!data || data.departments.length === 0) {
        document.getElementById('departmentSelectorGrid').innerHTML =
            '<div class="empty-state">No departments available. Add a department in the Admin Portal.</div>';
        return;
    }

    const selectorGrid = document.getElementById('departmentSelectorGrid');
    selectorGrid.innerHTML = data.departments.map(d => `
        <button type="button" class="dept-tile ${d.id === state.selectedDepartmentId ? 'active' : ''}" data-dept-id="${d.id}">
            <h3>${esc(d.name)}</h3>
            <p>Officer: ${esc(d.officerName)}</p>
            <span class="count-chip">Pending Queue: ${d.queueSize}</span>
        </button>
    `).join('');

    selectorGrid.querySelectorAll('.dept-tile').forEach(btn => {
        btn.addEventListener('click', () => {
            state.selectedDepartmentId = Number(btn.dataset.deptId);
            renderDepartmentSection();
        });
    });

    const dept = data.departments.find(d => d.id === state.selectedDepartmentId) || data.departments[0];
    state.selectedDepartmentId = dept.id;

    document.getElementById('selectedDeptTitle').textContent = `${dept.name} — Pending Queue`;
    document.getElementById('selectedDeptOfficer').textContent = `Assigned Officer: ${dept.officerName}`;
    document.getElementById('deptQueueSizeBadge').textContent = `Queue Size: ${dept.queueSize}`;

    const processBtn = document.getElementById('processNextBtn');
    processBtn.disabled = dept.queueSize === 0;

    const peekBox = document.getElementById('peekBox');
    if (dept.peekQuery) {
        const p = dept.peekQuery;
        peekBox.innerHTML = `
            <strong>Query #${p.id}: ${esc(p.subject)}</strong>
            <div class="query-meta">Applicant: ${esc(p.applicantName)} &bull; Filed: ${esc(p.dateFiled)}</div>
            <div>${esc(p.description)}</div>
        `;
    } else {
        peekBox.textContent = 'Queue is currently empty. No pending RTI queries waiting.';
    }

    const queueList = document.getElementById('deptQueueList');
    if (dept.queuedQueries.length === 0) {
        queueList.innerHTML = '<div class="empty-state">No waiting applications in this department queue.</div>';
    } else {
        queueList.innerHTML = dept.queuedQueries.map((q, idx) => `
            <div class="queue-card ${idx === 0 ? 'is-head' : ''}">
                <div class="queue-card-main">
                    <span class="queue-pos">${idx + 1}</span>
                    <div>
                        <strong>#${q.id} &mdash; ${esc(q.subject)}</strong>
                        <div class="query-meta">Applicant: ${esc(q.applicantName)} &bull; Filed: ${esc(q.dateFiled)}</div>
                        <div class="query-desc">${esc(q.description)}</div>
                    </div>
                </div>
                <button type="button" class="btn btn-danger btn-sm reject-query-btn" data-query-id="${q.id}">Reject</button>
            </div>
        `).join('');
    }

    const inProgBadge = document.getElementById('inProgressCountBadge');
    inProgBadge.textContent = `${dept.inProgressQueries.length} active`;

    const inProgList = document.getElementById('inProgressList');
    if (dept.inProgressQueries.length === 0) {
        inProgList.innerHTML = '<div class="empty-state">No IN_PROGRESS applications. Click "Process Next Query (Dequeue)" on the left to start reviewing the oldest application.</div>';
    } else {
        inProgList.innerHTML = dept.inProgressQueries.map(q => `
            <article class="query-item">
                <div class="query-item-top">
                    <h3>#${q.id} &mdash; ${esc(q.subject)}</h3>
                    ${statusBadge(q.status)}
                </div>
                <div class="query-meta">Applicant: <strong>${esc(q.applicantName)}</strong> &bull; Filed: ${esc(q.dateFiled)}</div>
                <p class="query-desc">${esc(q.description)}</p>
                <div class="officer-actions">
                    <textarea class="response-input" data-query-id="${q.id}" rows="3" placeholder="Write official response to applicant..."></textarea>
                    <div class="action-row">
                        <button type="button" class="btn btn-primary btn-sm submit-response-btn" data-query-id="${q.id}">Submit Official Response</button>
                        <button type="button" class="btn btn-danger btn-sm reject-query-btn" data-query-id="${q.id}">Reject Query</button>
                    </div>
                </div>
            </article>
        `).join('');
    }

    // Bind dynamic buttons in department workspace
    document.querySelectorAll('.submit-response-btn').forEach(btn => {
        btn.addEventListener('click', async () => {
            const qid = btn.dataset.queryId;
            const textarea = document.querySelector(`.response-input[data-query-id="${qid}"]`);
            const text = textarea ? textarea.value.trim() : '';
            if (!text) {
                showToast('Please enter an official response text before submitting.', 'error');
                return;
            }
            const res = await postForm('/api/queries/respond', { queryId: qid, responseText: text });
            if (res.success) {
                showToast(res.message, 'success');
                await loadOverview();
            }
        });
    });

    document.querySelectorAll('.reject-query-btn').forEach(btn => {
        btn.addEventListener('click', async () => {
            const qid = btn.dataset.queryId;
            const res = await postForm('/api/queries/reject', { queryId: qid });
            if (res.success) {
                showToast(res.message, 'success');
                await loadOverview();
            }
        });
    });
}

function renderAdminSection() {
    const data = state.overview;
    if (!data) return;

    // Assign officer department select
    const assignSelect = document.getElementById('assignDeptSelect');
    const prevDept = assignSelect.value;
    assignSelect.innerHTML = data.departments.map(d =>
        `<option value="${d.id}">${esc(d.name)} (Current: ${esc(d.officerName)})</option>`
    ).join('');
    if (prevDept) assignSelect.value = prevDept;

    // Departments Overview Table
    const deptBody = document.getElementById('adminDepartmentsBody');
    deptBody.innerHTML = data.departments.map(d => `
        <tr>
            <td>#${d.id}</td>
            <td><strong>${esc(d.name)}</strong></td>
            <td>${esc(d.officerName)}</td>
            <td><span class="count-chip">${d.queueSize}</span></td>
            <td>${d.peekQuery ? `#${d.peekQuery.id} &mdash; ${esc(d.peekQuery.subject)}` : '<span class="hint-text">Queue empty</span>'}</td>
        </tr>
    `).join('');

    // Filtered All Queries Table
    const filtered = data.allQueries.filter(q => {
        const matchesStatus = state.statusFilter === 'ALL' || q.status === state.statusFilter;
        const term = state.searchTerm;
        const matchesSearch = !term
            || q.subject.toLowerCase().includes(term)
            || q.applicantName.toLowerCase().includes(term)
            || q.departmentName.toLowerCase().includes(term)
            || String(q.id) === term;
        return matchesStatus && matchesSearch;
    });

    const queriesBody = document.getElementById('adminQueriesBody');
    if (filtered.length === 0) {
        queriesBody.innerHTML = '<tr><td colspan="7" style="text-align:center;color:#64748b;padding:20px;">No matching RTI applications found.</td></tr>';
        return;
    }

    queriesBody.innerHTML = filtered.map(q => `
        <tr>
            <td>#${q.id}</td>
            <td>${esc(q.applicantName)}</td>
            <td>${esc(q.departmentName)}</td>
            <td><strong>${esc(q.subject)}</strong></td>
            <td>${esc(q.dateFiled)}</td>
            <td>${statusBadge(q.status)}</td>
            <td><button type="button" class="btn btn-secondary btn-sm view-detail-btn" data-query-id="${q.id}">View</button></td>
        </tr>
    `).join('');

    queriesBody.querySelectorAll('.view-detail-btn').forEach(btn => {
        btn.addEventListener('click', () => {
            const q = data.allQueries.find(item => item.id === Number(btn.dataset.queryId));
            if (q) openDetailModal(q);
        });
    });
}

function openDetailModal(q) {
    document.getElementById('modalTitle').textContent = `RTI Query #${q.id}`;
    document.getElementById('modalBody').innerHTML = `
        <div>${statusBadge(q.status)}</div>
        <div><strong>Subject:</strong> ${esc(q.subject)}</div>
        <div><strong>Applicant:</strong> ${esc(q.applicantName)} (ID #${q.applicantId})</div>
        <div><strong>Department:</strong> ${esc(q.departmentName)} (ID #${q.departmentId})</div>
        <div><strong>Date Filed:</strong> ${esc(q.dateFiled)}</div>
        <div><strong>Description:</strong><p style="margin-top:4px;color:#334155;">${esc(q.description)}</p></div>
        ${q.response ? `
            <div class="response-box">
                <div class="response-box-title">Official Response (#${q.response.responseId} on ${esc(q.response.responseDate)})</div>
                <div>${esc(q.response.responseText)}</div>
            </div>
        ` : '<div class="empty-state">No official response recorded yet.</div>'}
    `;
    document.getElementById('detailModal').classList.remove('hidden');
}

function closeModal() {
    document.getElementById('detailModal').classList.add('hidden');
}

async function postForm(url, dataObj) {
    try {
        const body = new URLSearchParams();
        Object.entries(dataObj).forEach(([k, v]) => body.append(k, v == null ? '' : String(v)));
        const res = await fetch(url, {
            method: 'POST',
            headers: { 'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8' },
            body: body.toString()
        });
        const json = await res.json();
        if (!json.success) {
            showToast(json.message || 'Operation failed.', 'error');
        }
        return json;
    } catch (err) {
        showToast('Network error: ' + err.message, 'error');
        return { success: false, message: err.message };
    }
}

let toastTimer = null;
function showToast(message, type = 'success') {
    const toast = document.getElementById('toast');
    toast.textContent = message;
    toast.className = `toast ${type}`;
    if (toastTimer) clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
        toast.classList.add('hidden');
    }, 3500);
}

function statusBadge(status) {
    const label = String(status || '').replace('_', ' ');
    const cls = String(status || '').toLowerCase();
    return `<span class="badge badge-${esc(cls)}">${esc(label)}</span>`;
}

function esc(value) {
    return String(value == null ? '' : value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}
