import { useEffect, useRef, useState } from "react";
import {
  createLoan,
  fetchBooks,
  fetchHealth,
  fetchLoanDetail,
  fetchLoans,
  fetchMembers,
  fetchReport,
  pickUpLoan,
  renewLoan,
  returnLoan,
} from "./api/loansApi";

const EMPTY_FORM = { memberId: "", bookId: "", borrowDate: "" };
const EMPTY_FILTERS = { status: "", keyword: "", memberId: "" };

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  BORROWED: "Đang mượn",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const CONDITION_LABELS = {
  GOOD: "Bình thường",
  MINOR_DAMAGE: "Hỏng nhẹ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;
const signedPoints = (value) => `${value > 0 ? "+" : ""}${value}`;

export default function App() {
  const [today, setToday] = useState("...");
  const [books, setBooks] = useState([]);
  const [members, setMembers] = useState([]);
  const [loans, setLoans] = useState([]);
  const [form, setForm] = useState(EMPTY_FORM);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [banner, setBanner] = useState(null);
  const [extraDays, setExtraDays] = useState({});
  const [conditions, setConditions] = useState({});
  const [detail, setDetail] = useState(null);
  const [reportFilters, setReportFilters] = useState({ from: "", to: "" });
  const [report, setReport] = useState(null);
  const [reportPeriod, setReportPeriod] = useState(null);

  const listRequestSeq = useRef(0);

  async function refreshList(nextFilters = filters) {
    const seq = ++listRequestSeq.current;
    try {
      const [healthData, loansData, membersData] = await Promise.all([
        fetchHealth(),
        fetchLoans(nextFilters),
        fetchMembers(),
      ]);
      if (seq !== listRequestSeq.current) return;
      setToday(healthData.today);
      setLoans(loansData.loans);
      setMembers(membersData.members);
    } catch (err) {
      if (seq === listRequestSeq.current) {
        setBanner({ type: "err", text: err.message });
      }
    }
  }

  async function refreshReport(nextFilters = reportFilters) {
    if (!reportPeriod) return;
    try {
      const data = await fetchReport(nextFilters.from, nextFilters.to);
      setReport(data.report);
      setReportPeriod({ from: data.from, to: data.to });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    async function loadInitial() {
      try {
        const [healthData, booksData, membersData, loansData] = await Promise.all([
          fetchHealth(),
          fetchBooks(),
          fetchMembers(),
          fetchLoans(EMPTY_FILTERS),
        ]);
        setToday(healthData.today);
        setBooks(booksData.books);
        setMembers(membersData.members);
        setLoans(loansData.loans);
        setForm({
          memberId: String(membersData.members[0]?.id ?? ""),
          bookId: String(booksData.books[0]?.id ?? ""),
          borrowDate: healthData.today,
        });
      } catch (err) {
        setBanner({ type: "err", text: err.message });
      }
    }
    loadInitial();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createLoan({
        ...form,
        memberId: Number(form.memberId),
        bookId: Number(form.bookId),
      });
      setBanner({ type: "ok", text: `Đã tạo phiếu mượn #${data.loan.id}, hạn trả ${data.loan.dueDate}` });
      await refreshList();
      await refreshReport();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList(filters);
  }, [filters]);

  function changeFilter(field, value) {
    setFilters((previous) => ({ ...previous, [field]: value }));
  }

  async function handlePickUp(loanId) {
    try {
      const data = await pickUpLoan(loanId);
      setBanner({ type: "ok", text: `Đã nhận sách cho phiếu #${data.loan.id}` });
      await refreshList();
      await refreshReport();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleRenew(loanId) {
    try {
      const days = extraDays[loanId] ?? "3";
      const data = await renewLoan(loanId, Number(days));
      setBanner({ type: "ok", text: `Đã gia hạn phiếu #${data.loan.id} thêm ${days} ngày, phạt ${money(data.fine)}` });
      setDetail({ loan: data.loan, history: data.history });
      await refreshList();
      await refreshReport();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleReturn(loanId) {
    try {
      const condition = conditions[loanId] ?? "GOOD";
      const data = await returnLoan(loanId, condition);
      setBanner({
        type: "ok",
        text: `Đã trả phiếu #${data.loan.id}: phạt trễ ${money(data.loan.lateFine)}, phí hỏng ${money(data.loan.damageFee)}, điểm ${signedPoints(data.loan.pointsChange)}`,
      });
      setDetail((current) =>
        current && current.loan.id === loanId ? { loan: data.loan, history: current.history } : current
      );
      await refreshList();
      await refreshReport();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleShowHistory(loanId) {
    try {
      setDetail(await fetchLoanDetail(loanId));
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeReportFilter(field, value) {
    const next = { ...reportFilters, [field]: value };
    setReportFilters(next);
    if (next.from && next.to) {
      fetchReport(next.from, next.to)
        .then((data) => {
          setReport(data.report);
          setReportPeriod({ from: data.from, to: data.to });
        })
        .catch((err) => setBanner({ type: "err", text: err.message }));
    }
  }

  async function handleReport(event) {
    event.preventDefault();
    try {
      const data = await fetchReport(reportFilters.from, reportFilters.to);
      setReport(data.report);
      setReportPeriod({ from: data.from, to: data.to });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>BookNest</h1>
      <div className="meta">Quản lý mượn sách thư viện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo phiếu mượn (đặt giữ sách)</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select name="memberId" value={form.memberId} onChange={(e) => setForm({ ...form, memberId: e.target.value })}>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <select name="bookId" value={form.bookId} onChange={(e) => setForm({ ...form, bookId: e.target.value })}>
            {books.map((book) => (
              <option key={book.id} value={book.id}>
                {book.title}
              </option>
            ))}
          </select>
          <label>
            Ngày hẹn lấy <input type="date" name="borrowDate" value={form.borrowDate} onChange={(e) => setForm({ ...form, borrowDate: e.target.value })} />
          </label>
          <button type="submit">Tạo phiếu</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select name="status" value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <input
            name="keyword"
            placeholder="Tìm theo tên sách"
            value={filters.keyword}
            onChange={(e) => changeFilter("keyword", e.target.value)}
          />
          <select name="memberId" value={filters.memberId} onChange={(e) => changeFilter("memberId", e.target.value)}>
            <option value="">Tất cả thành viên</option>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName}
              </option>
            ))}
          </select>
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Sách</th><th>Thành viên</th><th>Ngày mượn</th><th>Hạn trả</th><th>Gia hạn</th><th>Phạt</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loans.map((loan) => (
              <tr key={loan.id}>
                <td>{loan.id}</td>
                <td>{loan.book?.title}</td>
                <td>{loan.member?.fullName} ({loan.member?.points} điểm)</td>
                <td>{loan.borrowDate}</td>
                <td>{loan.dueDate}</td>
                <td>{loan.renewalCount} lần / {loan.renewedDays} ngày</td>
                <td>{money(loan.renewalFine + loan.lateFine)}</td>
                <td>{STATUS_LABELS[loan.status] || loan.status}</td>
                <td className="actions">
                  {loan.status === "RESERVED" && (
                    <button type="button" onClick={() => handlePickUp(loan.id)}>Nhận sách</button>
                  )}
                  {loan.status === "BORROWED" && (
                    <>
                      <input
                        type="number"
                        min="1"
                        max="7"
                        name={`extraDays-${loan.id}`}
                        className="days-input"
                        aria-label={`Số ngày gia hạn phiếu ${loan.id}`}
                        value={extraDays[loan.id] ?? "3"}
                        onChange={(e) => setExtraDays({ ...extraDays, [loan.id]: e.target.value })}
                      />
                      <button type="button" onClick={() => handleRenew(loan.id)}>Gia hạn</button>
                      <select
                        name={`condition-${loan.id}`}
                        aria-label={`Tình trạng sách phiếu ${loan.id}`}
                        value={conditions[loan.id] ?? "GOOD"}
                        onChange={(e) => setConditions({ ...conditions, [loan.id]: e.target.value })}
                      >
                        {Object.entries(CONDITION_LABELS).map(([value, label]) => (
                          <option key={value} value={value}>{label}</option>
                        ))}
                      </select>
                      <button type="button" onClick={() => handleReturn(loan.id)}>Trả sách</button>
                    </>
                  )}
                  <button type="button" className="secondary" onClick={() => handleShowHistory(loan.id)}>
                    Lịch sử
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {detail && (
        <div className="card">
          <div className="card-head">
            <h3>Lịch sử gia hạn — phiếu #{detail.loan.id} ({detail.loan.book?.title})</h3>
            <button type="button" className="secondary" onClick={() => setDetail(null)}>Đóng</button>
          </div>
          {detail.history.length === 0 ? (
            <p>Phiếu này chưa được gia hạn lần nào.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th><th>Hạn trả cũ</th><th>Hạn trả mới</th><th>Số ngày thêm</th><th>Phạt</th><th>Ngày thực hiện</th>
                </tr>
              </thead>
              <tbody>
                {detail.history.map((item, index) => (
                  <tr key={item.id}>
                    <td>{index + 1}</td>
                    <td>{item.oldDueDate}</td>
                    <td>{item.newDueDate}</td>
                    <td>{item.extraDays}</td>
                    <td>{money(item.fine)}</td>
                    <td>{item.createdAt}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}

      <div className="card">
        <h3>Báo cáo theo thành viên</h3>
        <form className="filter-row" onSubmit={handleReport}>
          <label>
            Từ ngày <input type="date" name="from" value={reportFilters.from} onChange={(e) => changeReportFilter("from", e.target.value)} />
          </label>
          <label>
            Đến ngày <input type="date" name="to" value={reportFilters.to} onChange={(e) => changeReportFilter("to", e.target.value)} />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <>
            <div className="meta">
              Khoảng ngày: {reportPeriod?.from} → {reportPeriod?.to}
            </div>
            {report.length === 0 ? (
              <p>Không có phiếu trả nào trong khoảng ngày này.</p>
            ) : (
              <table>
                <thead>
                  <tr>
                    <th>Mã thành viên</th><th>Tên thành viên</th><th>Số phiếu đã trả</th><th>Số phiếu trả trễ</th><th>Tổng phạt</th>
                  </tr>
                </thead>
                <tbody>
                  {report.map((row) => (
                    <tr key={row.memberId}>
                      <td>{row.memberId}</td>
                      <td>{row.fullName}</td>
                      <td>{row.returnedCount}</td>
                      <td>{row.lateReturnCount}</td>
                      <td>{money(row.totalFine)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </>
        )}
      </div>
    </div>
  );
}
