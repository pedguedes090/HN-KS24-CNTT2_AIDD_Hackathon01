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

export async function fetchLoans({ status = "", keyword = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (keyword) params.set("keyword", keyword);
  const query = params.toString();
  return parseResponse(await fetch(`/api/loans${query ? `?${query}` : ""}`));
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
