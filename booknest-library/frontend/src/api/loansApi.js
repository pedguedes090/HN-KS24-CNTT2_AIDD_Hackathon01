async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchBooks() {
  return parseResponse(await fetch("/api/books"));
}

export async function fetchMembers() {
  return parseResponse(await fetch("/api/members"));
}

export async function fetchLoans({ status = "", keyword = "", memberId = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (keyword) params.set("keyword", keyword);
  if (memberId) params.set("memberId", memberId);
  const query = params.toString();
  return parseResponse(await fetch(`/api/loans${query ? `?${query}` : ""}`));
}

export async function pickUpLoan(loanId) {
  return parseResponse(await fetch(`/api/loans/${loanId}/pickup`, { method: "POST" }));
}

export async function fetchLoanDetail(loanId) {
  return parseResponse(await fetch(`/api/loans/${loanId}`));
}

export async function renewLoan(loanId, extraDays) {
  return parseResponse(
    await fetch(`/api/loans/${loanId}/renew`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ extraDays }),
    })
  );
}

export async function createLoan(payload) {
  return parseResponse(
    await fetch("/api/loans", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload),
    })
  );
}

export async function returnLoan(loanId, condition) {
  return parseResponse(
    await fetch(`/api/loans/${loanId}/return`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ condition }),
    })
  );
}

export async function fetchReport(from, to) {
  const params = new URLSearchParams({ from, to });
  return parseResponse(await fetch(`/api/reports/members?${params.toString()}`));
}
