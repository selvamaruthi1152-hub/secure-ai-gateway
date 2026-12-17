(() => {
    "use strict";

    const API = "/api/v1";
    let adminKey = null;
    let currentPage = "overview";
    let requestPage = 0;
    const pageSize = 20;
    let selectedTenant = "";
    let refreshTimer = null;
    let latestRequests = [];

    const $ = (id) => document.getElementById(id);

    function escapeHtml(value) {
        return String(value ?? "").replace(/[&<>"']/g, (char) => ({
            "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
        })[char]);
    }

    function number(value) {
        return Number(value ?? 0).toLocaleString();
    }

    function dateTime(value) {
        if (!value) return "—";
        const date = new Date(value);
        return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
    }

    const STATUS_LABELS = {
        200: "OK",
        400: "Bad request",
        401: "Unauthorized",
        403: "Forbidden",
        404: "Not found",
        405: "Method blocked",
        429: "Rate limited",
        500: "Server error",
        502: "Bad gateway",
        503: "Unavailable",
        504: "Timeout"
    };

    function statusClass(status) {
        const code = Number(status);
        if (code >= 200 && code < 300) return "success";
        if (code === 429 || code === 408) return "warning";
        if (code === 401 || code === 403 || code === 404 || code === 405) return "info";
        if (code >= 400 && code < 500) return "warning";
        if (code >= 500) return "danger";
        return "neutral";
    }

    function statusLabel(code) {
        const n = Number(code);
        const name = STATUS_LABELS[n] || (n >= 500 ? "Server error" : n >= 400 ? "Client error" : "Response");
        return `${n} ${name}`;
    }

    function badge(label, kind) {
        return `<span class="status-pill ${kind}">${escapeHtml(label)}</span>`;
    }

    function statusBadge(code) {
        return badge(statusLabel(code), statusClass(code));
    }

    function toast(message, isError = false) {
        const node = document.createElement("div");
        node.className = `toast${isError ? " error" : ""}`;
        node.textContent = message;
        $("toast-container").appendChild(node);
        setTimeout(() => node.remove(), 3600);
    }

    async function api(path, options = {}) {
        if (!adminKey) throw new Error("Your admin session has expired.");

        const headers = new Headers(options.headers || {});
        headers.set("X-Admin-Key", adminKey);

        if (options.body !== undefined) {
            headers.set("Content-Type", "application/json");
        }

        const response = await fetch(`${API}${path}`, {
            ...options,
            headers,
            cache: "no-store"
        });

        if (response.status === 401) {
            logout("Administrator key was rejected. Check GATEWAY_ADMIN_KEY in .env and sign in again.");
            throw new Error("Unauthorized");
        }

        if (response.status === 204) return null;

        const text = await response.text();
        let data = null;

        try {
            data = text ? JSON.parse(text) : null;
        } catch {
            data = { message: text || "Unexpected server response." };
        }

        if (!response.ok) {
            throw new Error(data?.message || data?.error || `Request failed (${response.status})`);
        }

        return data;
    }

    function showLoginError(message) {
        $("login-error").textContent = message || "";
    }

    function logout(message = "") {
        adminKey = null;
        selectedTenant = "";
        if (refreshTimer) clearInterval(refreshTimer);
        $("app").classList.add("hidden");
        $("login-screen").classList.remove("hidden");
        $("admin-key").value = "";
        showLoginError(message);
    }

    async function login(event) {
        event.preventDefault();
        const key = $("admin-key").value.trim();
        if (!key) return;

        const button = $("login-form").querySelector("button");
        button.disabled = true;
        button.textContent = "Connecting…";
        showLoginError("");

        adminKey = key;

        try {
            const overview = await api("/monitoring/overview");
            $("login-screen").classList.add("hidden");
            $("app").classList.remove("hidden");
            $("admin-key").value = "";
            showPage("overview", false);
            await Promise.allSettled([
                loadOverview(overview),
                loadRequests(0),
                loadTenants(),
                loadHealth()
            ]);
            refreshTimer = setInterval(() => {
                if (document.visibilityState === "visible" && adminKey) {
                    refreshCurrentPage();
                }
            }, 10000);
        } catch (error) {
            if (adminKey) {
                adminKey = null;
                showLoginError(error.message || "Unable to connect.");
            }
        } finally {
            button.disabled = false;
            button.innerHTML = 'Connect to gateway <span>→</span>';
        }
    }

    function showPage(page, refresh = true) {
        currentPage = page;
        document.querySelectorAll(".page").forEach((element) => {
            element.classList.toggle("active", element.id === `page-${page}`);
        });
        document.querySelectorAll(".nav-item").forEach((element) => {
            element.classList.toggle("active", element.dataset.page === page);
        });

        const titles = {
            overview: "Overview",
            requests: "Request activity",
            tenants: "Tenant management",
            keys: "API key management"
        };

        $("page-title").textContent = titles[page];
        $("breadcrumb-page").textContent = titles[page].toUpperCase();

        if (refresh) {
            refreshCurrentPage();
        }
    }

    async function refreshCurrentPage() {
        if (!adminKey) return;

        try {
            if (currentPage === "overview") {
                await Promise.all([loadOverview(), loadRequests(0), loadHealth()]);
            } else if (currentPage === "requests") {
                await loadRequests(requestPage);
            } else if (currentPage === "tenants") {
                await loadTenants();
            } else if (currentPage === "keys") {
                await loadTenants();
                if (selectedTenant) await loadKeys(selectedTenant);
            }
        } catch (error) {
            toast(error.message, true);
        }
    }

    async function loadOverview(data = null) {
        try {
            if (data === null) {
                data = await api("/monitoring/overview");
            }
            $("metric-total").textContent = number(data.total_requests);
            $("metric-success").textContent = number(data.successful_requests);
            $("metric-failed").textContent = number(data.failed_requests);
            $("metric-tenants").textContent = number(data.active_tenants);
            $("metric-latency").textContent = number(data.average_latency_ms);
            $("metric-p95").textContent = number(data.p95_latency_ms);
            $("metric-limited").textContent = number(data.rate_limited_requests);
            $("metric-pii").textContent = number(data.pii_redactions);
            $("last-updated").textContent = `Updated ${new Date().toLocaleTimeString()}`;
        } catch (error) {
            $("last-updated").textContent = "Unable to refresh";
            throw error;
        }
    }

    async function loadHealth() {
        try {
            const response = await fetch("/health", { cache: "no-store" });
            if (!response.ok) throw new Error("Gateway unavailable");
            const data = await response.json();
            $("health-pill").textContent = "OPERATIONAL";
            $("health-pill").className = "status-pill success";
            $("health-gateway").textContent = data.status || "Healthy";
            $("health-gateway").className = "green-text";
        } catch {
            $("health-pill").textContent = "UNAVAILABLE";
            $("health-pill").className = "status-pill danger";
            $("health-gateway").textContent = "Unavailable";
            $("health-gateway").className = "red-text";
        }
    }

    function setMixBar(barId, valueId, count, total) {
        const bar = $(barId);
        const value = $(valueId);
        if (bar) {
            const percent = total > 0 ? Math.round((count / total) * 100 / 5) * 5 : 0;
            bar.dataset.width = String(Math.min(100, Math.max(0, percent)));
        }
        if (value) value.textContent = number(count);
    }

    function updateStatusMix(rows) {
        const total = rows?.length || 0;
        let success = 0;
        let client = 0;
        let server = 0;

        for (const row of rows || []) {
            const code = Number(row.status_code);
            if (code >= 200 && code < 300) success += 1;
            else if (code >= 400 && code < 500) client += 1;
            else if (code >= 500) server += 1;
        }

        setMixBar("mix-2xx", "mix-2xx-val", success, total);
        setMixBar("mix-4xx", "mix-4xx-val", client, total);
        setMixBar("mix-5xx", "mix-5xx-val", server, total);
    }

    function requestRows(rows, overview = false) {
        if (!rows?.length) {
            return `<tr><td colspan="${overview ? 4 : 9}" class="empty">No request records found.</td></tr>`;
        }

        return rows.map((row) => {
            const status = Number(row.status_code);
            if (overview) {
                return `<tr>
                    <td class="mono request-id">${escapeHtml(String(row.request_id || "").slice(0, 8))}…</td>
                    <td>${escapeHtml(row.endpoint)}</td>
                    <td>${statusBadge(status)}</td>
                    <td>${number(row.duration_ms)} ms</td>
                </tr>`;
            }

            return `<tr>
                <td class="mono request-id" title="${escapeHtml(row.request_id)}">${escapeHtml(String(row.request_id || "").slice(0, 13))}…</td>
                <td>${escapeHtml(row.tenant_id || "—")}</td>
                <td>${escapeHtml(row.http_method)} ${escapeHtml(row.endpoint)}</td>
                <td>${statusBadge(status)}</td>
                <td>${escapeHtml(row.provider)}</td>
                <td>${escapeHtml(row.model || "—")}</td>
                <td>${number(row.duration_ms)} ms</td>
                <td>${number(row.pii_redactions)}</td>
                <td>${escapeHtml(dateTime(row.created_at))}</td>
            </tr>`;
        }).join("");
    }

    async function loadRequests(page = 0) {
        const tenant = currentPage === "requests" ? $("filter-tenant").value.trim() : "";
        const status = currentPage === "requests" ? $("filter-status").value : "";
        const params = new URLSearchParams({ page: String(page), size: String(pageSize) });
        if (tenant) params.set("tenantId", tenant);
        if (status) params.set("statusCode", status);

        const data = await api(`/monitoring/requests?${params.toString()}`);
        latestRequests = data.content || [];
        updateStatusMix(latestRequests);

        $("overview-requests").innerHTML = requestRows(latestRequests.slice(0, 6), true);

        if (currentPage === "requests") {
            $("requests-table").innerHTML = requestRows(latestRequests);
            $("request-count").textContent = `${number(data.totalElements)} recorded requests`;
            $("page-indicator").textContent = `Page ${Number(data.page) + 1} of ${Math.max(1, data.totalPages)}`;
            $("prev-page").disabled = page <= 0;
            $("next-page").disabled = page + 1 >= data.totalPages;
            requestPage = page;
        }
    }

    async function loadTenants() {
        const tenants = await api("/tenants");
        const list = Array.isArray(tenants) ? tenants : [];

        $("tenants-table").innerHTML = list.length ? list.map((tenant) => {
            const active = tenant.status === "ACTIVE";
            const action = active ? "SUSPENDED" : "ACTIVE";
            const label = active ? "Suspend" : "Activate";
            return `<tr>
                <td class="mono">${escapeHtml(tenant.tenantId)}</td>
                <td><strong>${escapeHtml(tenant.name)}</strong></td>
                <td>${escapeHtml(tenant.contactEmail || "—")}</td>
                <td>${number(tenant.rateLimitRps)} req / ${number(tenant.rateLimitWindowSeconds)} sec</td>
                <td>${badge(tenant.status, active ? "success" : "warning")}</td>
                <td>${tenant.status === "REVOKED" ? "—" : `<button class="action-button ${active ? "danger-action" : ""}" data-tenant-status="${escapeHtml(tenant.tenantId)}" data-next-status="${action}">${label}</button>`}</td>
            </tr>`;
        }).join("") : `<tr><td colspan="6" class="empty">No tenants registered yet. Create your first tenant to get started.</td></tr>`;

        const select = $("key-tenant-select");
        const previous = selectedTenant || select.value;
        select.innerHTML = '<option value="">Select tenant</option>' + list.map((tenant) =>
            `<option value="${escapeHtml(tenant.tenantId)}">${escapeHtml(tenant.name)} (${escapeHtml(tenant.tenantId)})</option>`
        ).join("");

        if (list.some((tenant) => tenant.tenantId === previous)) {
            select.value = previous;
            selectedTenant = previous;
        } else {
            selectedTenant = "";
            select.value = "";
            $("keys-table").innerHTML = '<tr><td colspan="4" class="empty">Select a tenant to view credentials.</td></tr>';
            $("key-list-caption").textContent = "Select a tenant to view credentials.";
            $("create-key-button").disabled = true;
            $("keys-refresh").disabled = true;
        }
    }

    async function loadKeys(tenantId) {
        if (!tenantId) return;
        const keys = await api(`/tenants/${encodeURIComponent(tenantId)}/api-keys`);
        $("key-list-caption").textContent = `${keys.length} credential(s) for ${tenantId}`;

        $("keys-table").innerHTML = keys.length ? keys.map((key) => {
            const active = key.status === "ACTIVE";
            return `<tr>
                <td class="mono">${escapeHtml(key.keyPrefix)}</td>
                <td>${escapeHtml(key.name || "Unnamed key")}</td>
                <td>${badge(key.status, active ? "success" : "danger")}</td>
                <td>${active ? `<button class="action-button danger-action" data-revoke-key="${escapeHtml(key.keyPrefix)}">Revoke</button>` : "—"}</td>
            </tr>`;
        }).join("") : '<tr><td colspan="4" class="empty">No API keys exist for this tenant.</td></tr>';

        $("create-key-button").disabled = false;
        $("keys-refresh").disabled = false;
    }

    function openModal(title, html) {
        $("modal-title").textContent = title;
        $("modal-content").innerHTML = html;
        $("modal").classList.remove("hidden");
    }

    function closeModal() {
        $("modal").classList.add("hidden");
        $("modal-content").replaceChildren();
    }

    function registerTenantDialog() {
        openModal("Register a tenant", `
            <form id="tenant-form">
                <div class="form-field"><label for="tenant-id">Tenant ID</label><input id="tenant-id" maxlength="64" required placeholder="e.g. acme-production"></div>
                <div class="form-field"><label for="tenant-name">Organization name</label><input id="tenant-name" maxlength="200" required placeholder="Organization name"></div>
                <div class="form-field"><label for="tenant-email">Contact email</label><input id="tenant-email" type="email" maxlength="320" placeholder="admin@example.com"></div>
                <div class="form-actions"><button type="button" class="button secondary" data-close="true">Cancel</button><button class="button primary" type="submit">Register tenant</button></div>
            </form>
        `);

        $("tenant-form").addEventListener("submit", async (event) => {
            event.preventDefault();
            const button = event.currentTarget.querySelector('[type="submit"]');
            button.disabled = true;
            try {
                await api("/tenants", {
                    method: "POST",
                    body: JSON.stringify({
                        tenantId: $("tenant-id").value.trim(),
                        name: $("tenant-name").value.trim(),
                        contactEmail: $("tenant-email").value.trim() || null
                    })
                });
                closeModal();
                toast("Tenant registered successfully.");
                // A failed refresh must not turn a successful write into an error.
                await Promise.allSettled([loadTenants(), loadOverview()]);
            } catch (error) {
                toast(error.message, true);
                button.disabled = false;
            }
        });
    }

    async function changeTenantStatus(tenantId, status) {
        const action = status === "SUSPENDED" ? "suspend" : "activate";
        if (!confirm(`Are you sure you want to ${action} tenant "${tenantId}"?`)) return;

        try {
            await api(`/tenants/${encodeURIComponent(tenantId)}/status`, {
                method: "PUT",
                body: JSON.stringify({ status })
            });
            toast(`Tenant ${status === "SUSPENDED" ? "suspended" : "activated"} successfully.`);
            await Promise.allSettled([loadTenants(), loadOverview()]);
        } catch (error) {
            toast(error.message, true);
        }
    }

    function createKeyDialog() {
        if (!selectedTenant) return;

        openModal("Create API key", `
            <form id="key-form">
                <p class="muted">Create a credential for <strong>${escapeHtml(selectedTenant)}</strong>.</p>
                <div class="form-field"><label for="key-name">Key name</label><input id="key-name" maxlength="200" placeholder="e.g. Production backend" required></div>
                <div class="form-actions"><button type="button" class="button secondary" data-close="true">Cancel</button><button type="submit" class="button primary">Generate key</button></div>
            </form>
        `);

        $("key-form").addEventListener("submit", async (event) => {
            event.preventDefault();
            const button = event.currentTarget.querySelector('[type="submit"]');
            button.disabled = true;

            try {
                const result = await api(`/tenants/${encodeURIComponent(selectedTenant)}/api-keys`, {
                    method: "POST",
                    body: JSON.stringify({ tenantId: selectedTenant, name: $("key-name").value.trim() })
                });

                const secret = result.apiKey;
                openModal("API key created", `
                    <div class="warning-box"><strong>Important:</strong> This secret is displayed only once. Copy it now and store it securely. You cannot retrieve it later.</div>
                    <div class="generated-key"><code id="generated-secret"></code><button id="copy-secret" class="button secondary">Copy</button></div>
                    <div class="form-actions"><button id="finish-key" class="button primary">I've saved the key</button></div>
                `);
                $("generated-secret").textContent = secret || "No secret was returned.";
                $("copy-secret").addEventListener("click", async () => {
                    try {
                        await navigator.clipboard.writeText(secret);
                        toast("API key copied.");
                    } catch {
                        toast("Clipboard access was blocked. Select and copy the key manually.", true);
                    }
                });
                $("finish-key").addEventListener("click", async () => {
                    closeModal();
                    await loadKeys(selectedTenant);
                    toast("API key list refreshed.");
                });
            } catch (error) {
                toast(error.message, true);
                button.disabled = false;
            }
        });
    }

    async function revokeKey(prefix) {
        if (!confirm(`Revoke API key ${prefix}? This action cannot be undone.`)) return;

        try {
            await api(`/tenants/${encodeURIComponent(selectedTenant)}/api-keys/${encodeURIComponent(prefix)}`, {
                method: "DELETE"
            });
            toast("API key revoked.");
            await loadKeys(selectedTenant);
        } catch (error) {
            toast(error.message, true);
        }
    }

    $("login-form").addEventListener("submit", login);
    $("logout-button").addEventListener("click", () => logout());
    $("navigation").addEventListener("click", (event) => {
        const button = event.target.closest("[data-page]");
        if (button) showPage(button.dataset.page);
    });

    $("refresh-button").addEventListener("click", refreshCurrentPage);
    $("requests-refresh").addEventListener("click", () => loadRequests(requestPage).catch((e) => toast(e.message, true)));
    $("tenants-refresh").addEventListener("click", () => loadTenants().catch((e) => toast(e.message, true)));
    $("keys-refresh").addEventListener("click", () => loadKeys(selectedTenant).catch((e) => toast(e.message, true)));
    $("apply-filters").addEventListener("click", () => loadRequests(0).catch((e) => toast(e.message, true)));
    $("prev-page").addEventListener("click", () => loadRequests(Math.max(0, requestPage - 1)).catch((e) => toast(e.message, true)));
    $("next-page").addEventListener("click", () => loadRequests(requestPage + 1).catch((e) => toast(e.message, true)));
    $("new-tenant-button").addEventListener("click", registerTenantDialog);
    $("create-key-button").addEventListener("click", createKeyDialog);

    $("key-tenant-select").addEventListener("change", async (event) => {
        selectedTenant = event.target.value;
        if (!selectedTenant) {
            $("create-key-button").disabled = true;
            $("keys-refresh").disabled = true;
            $("keys-table").innerHTML = '<tr><td colspan="4" class="empty">Select a tenant to view credentials.</td></tr>';
            $("key-list-caption").textContent = "Select a tenant to view credentials.";
            return;
        }
        try {
            await loadKeys(selectedTenant);
        } catch (error) {
            toast(error.message, true);
        }
    });

    $("tenants-table").addEventListener("click", (event) => {
        const button = event.target.closest("[data-tenant-status]");
        if (button) changeTenantStatus(button.dataset.tenantStatus, button.dataset.nextStatus);
    });

    $("keys-table").addEventListener("click", (event) => {
        const button = event.target.closest("[data-revoke-key]");
        if (button) revokeKey(button.dataset.revokeKey);
    });

    $("modal").addEventListener("click", (event) => {
        if (event.target.dataset.close === "true") closeModal();
    });

    document.addEventListener("click", (event) => {
        const button = event.target.closest("[data-go]");
        if (button) showPage(button.dataset.go);
    });

    document.addEventListener("keydown", (event) => {
        if (event.key === "Escape") closeModal();
    });
})();
