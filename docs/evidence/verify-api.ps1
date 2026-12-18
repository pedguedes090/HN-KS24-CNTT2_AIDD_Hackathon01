# Real HTTP verification for BookNest - runs against a LIVE backend and a freshly loaded database/init.sql.
# Inputs are real HTTP calls; every line shows the literal status code and response body.
# Requires PowerShell 7+ (pwsh). Set BOOKNEST_DB_PASSWORD to the same value as DB_PASSWORD in booknest-library/.env
# (the password is never stored in this file). Example: $env:BOOKNEST_DB_PASSWORD = "<your MySQL password>"; pwsh -File docs/evidence/verify-api.ps1
param(
  [string]$BaseUrl = "http://localhost:8080",
  [string]$MysqlExe = "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe",
  [string]$DbPassword = $env:BOOKNEST_DB_PASSWORD
)
if ([string]::IsNullOrEmpty($DbPassword)) {
  throw "Set BOOKNEST_DB_PASSWORD (same value as DB_PASSWORD in booknest-library/.env) before running this script."
}
$env:MYSQL_PWD = $DbPassword

function Sql([string]$query) {
  Write-Output ("SQL> " + $query)
  & $MysqlExe -u root -N --default-character-set=utf8mb4 booknest_db -e $query 2>&1 | ForEach-Object { Write-Output ("SQL< " + $_) }
}

function Invoke-Api([string]$method, [string]$path, [string]$body) {
  $params = @{ Method = $method; Uri = "$BaseUrl$path"; SkipHttpErrorCheck = $true }
  if ($PSBoundParameters.ContainsKey("body")) {
    $params.ContentType = "application/json"
    $params.Body = $body
  }
  try {
    $resp = Invoke-WebRequest @params
    $text = (($resp.Content -replace "\s+", " ").Trim())
    $desc = "$method $path"
    if ($PSBoundParameters.ContainsKey("body")) { $desc += " body=$body" }
    Write-Output ("{0} -> HTTP {1} {2}" -f $desc, [int]$resp.StatusCode, $text)
  } catch {
    Write-Output ("$method $path -> ERROR " + $_.Exception.Message)
  }
}

$health = Invoke-RestMethod -Uri "$BaseUrl/api/health" -TimeoutSec 5
Write-Output ("===== SETUP =====")
Write-Output ("GET /api/health -> " + ($health | ConvertTo-Json -Compress))
Sql "SELECT COUNT(*) AS loans_before FROM loans"

Write-Output "===== 4.1 SEARCH + MEMBER FILTER ====="
Invoke-Api "GET" "/api/loans?keyword=harry"
Invoke-Api "GET" "/api/loans?keyword=%20%20Clean%20Code%20%20"
Invoke-Api "GET" "/api/loans?keyword=%20%20%20"
Invoke-Api "GET" "/api/loans?memberId=abc"
Invoke-Api "GET" "/api/loans?memberId=0"
Invoke-Api "GET" "/api/loans?memberId=-1"
Invoke-Api "GET" "/api/loans?memberId=1.5"
Invoke-Api "GET" "/api/loans?memberId=9999"
Invoke-Api "GET" "/api/loans?memberId="
Invoke-Api "GET" "/api/loans?memberId=01"
Invoke-Api "GET" "/api/loans?memberId=3&status=BORROWED&keyword=clean"

Write-Output "===== 4.1 PICKUP ====="
Invoke-Api "POST" "/api/loans/2/pickup"
Invoke-Api "POST" "/api/loans/3/pickup"
Invoke-Api "POST" "/api/loans/5/pickup"
Invoke-Api "POST" "/api/loans/9999/pickup"
Invoke-Api "POST" "/api/loans/abc/pickup"
Invoke-Api "POST" "/api/loans/1/pickup"
Invoke-Api "POST" "/api/loans/4/pickup"

Write-Output "===== 4.2 RENEW: NOT OVERDUE + SECOND + THIRD RENEWAL ====="
Invoke-Api "POST" "/api/loans/5/renew" '{"extraDays":3}'
Invoke-Api "POST" "/api/loans/5/renew" '{"extraDays":2}'
Invoke-Api "POST" "/api/loans/5/renew" '{"extraDays":1}'

Write-Output "===== 4.2 RENEW: INVALID extraDays (loan #6 untouched, valid loan) ====="
Invoke-Api "POST" "/api/loans/6/renew"
Invoke-Api "POST" "/api/loans/6/renew" '{}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":0}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":8}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":2.5}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":"3"}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":"abc"}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":true}'
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":3.0}'
Invoke-Api "POST" "/api/loans/6/renew" '[]'
Invoke-Api "POST" "/api/loans/6/renew" '[3]'

Write-Output "===== 4.2 RENEW: OVERDUE 3 DAYS + HISTORY IMMEDIATELY (NO DB RESET) ====="
Invoke-Api "POST" "/api/loans/6/renew" '{"extraDays":7}'
Invoke-Api "GET" "/api/loans/6"
Sql "SELECT id, loan_id, old_due_date, new_due_date, extra_days, fine, created_at FROM renewal_logs ORDER BY id"

Write-Output "===== 4.2 RENEW: 409 RULES + QUOTA BOUNDARY (10 ALLOWED, 11 BLOCKED) ====="
Invoke-Api "POST" "/api/loans/7/renew" '{"extraDays":2}'
Invoke-Api "POST" "/api/loans/9/renew" '{"extraDays":1}'
Invoke-Api "POST" "/api/loans/10/renew" '{"extraDays":4}'
Invoke-Api "POST" "/api/loans/10/renew" '{"extraDays":3}'
Invoke-Api "POST" "/api/loans/19/renew" '{"extraDays":1}'
Invoke-Api "POST" "/api/loans/12/renew" '{"extraDays":1}'
Invoke-Api "POST" "/api/loans/13/renew" '{"extraDays":1}'
Invoke-Api "POST" "/api/loans/9999/renew" '{"extraDays":1}'
Invoke-Api "GET" "/api/loans/abc"

Write-Output "===== 4.2 RENEW: OVERDUE 4 / 5 / 6 DAY BOUNDARIES (temporary SQL fixture on loan #11, book 4: dailyFine=8000, price=240000) ====="
Sql "UPDATE loans SET due_date='2026-12-18', renewal_count=0, renewed_days=0, renewal_fine=0 WHERE id=11; DELETE FROM renewal_logs WHERE loan_id=11"
Invoke-Api "POST" "/api/loans/11/renew" '{"extraDays":2}'
Sql "UPDATE loans SET due_date='2026-12-17', renewal_count=0, renewed_days=0, renewal_fine=0 WHERE id=11; DELETE FROM renewal_logs WHERE loan_id=11"
Invoke-Api "POST" "/api/loans/11/renew" '{"extraDays":1}'
Sql "UPDATE loans SET due_date='2026-12-16', renewal_count=0, renewed_days=0, renewal_fine=0 WHERE id=11"
Invoke-Api "POST" "/api/loans/11/renew" '{"extraDays":1}'
Sql "UPDATE loans SET due_date='2026-12-28', renewal_count=0, renewed_days=0, renewal_fine=0 WHERE id=11; DELETE FROM renewal_logs WHERE loan_id=11"

Write-Output "===== 4.3 RETURN: GOOD DEFAULT / {} / MINOR_DAMAGE / LATE / CAP / CLAMP ====="
Invoke-Api "POST" "/api/loans/5/return"
Invoke-Api "POST" "/api/loans/5/pickup"
Invoke-Api "POST" "/api/loans/5/renew" '{"extraDays":1}'
Invoke-Api "POST" "/api/loans/5/return" '{"condition":"GOOD"}'
Invoke-Api "POST" "/api/loans/6/return" '{}'
Invoke-Api "POST" "/api/loans/7/return" '{"condition":"MINOR_DAMAGE"}'
Invoke-Api "POST" "/api/loans/8/return" '{"condition":"GOOD"}'
Sql "UPDATE loans SET due_date='2026-12-20' WHERE id=20"
Invoke-Api "POST" "/api/loans/20/return" '{"condition":"GOOD"}'
Invoke-Api "POST" "/api/loans/4/return" '{"condition":"MINOR_DAMAGE"}'

Write-Output "===== 4.3 RETURN: INVALID CONDITION + INVALID STATE + NOT FOUND ====="
Invoke-Api "POST" "/api/loans/10/return" '{"condition":"BAD"}'
Invoke-Api "POST" "/api/loans/10/return" '{"condition":"good"}'
Invoke-Api "POST" "/api/loans/10/return" '{"condition":123}'
Invoke-Api "POST" "/api/loans/10/return" '{"condition":null}'
Invoke-Api "POST" "/api/loans/10/return" '"GOOD"'
Invoke-Api "POST" "/api/loans/10/return" '[]'
Invoke-Api "POST" "/api/loans/2/return" '{"condition":"GOOD"}'
Invoke-Api "POST" "/api/loans/12/return" '{"condition":"GOOD"}'
Invoke-Api "POST" "/api/loans/13/return" '{"condition":"GOOD"}'
Invoke-Api "POST" "/api/loans/9999/return" '{"condition":"GOOD"}'

Sql "SELECT id, member_id, status, late_fine, damage_fee, points_change, return_condition, returned_date FROM loans WHERE id IN (4,5,6,7,8,20) ORDER BY id"
Sql "SELECT id, full_name, points FROM members ORDER BY id"
Invoke-Api "GET" "/api/loans/7"

Write-Output "===== 4.3 REPORT ====="
Invoke-Api "GET" "/api/reports/members?from=2026-12-01&to=2026-12-21"
Invoke-Api "GET" "/api/reports/members?from=2026-12-12&to=2026-12-12"
Invoke-Api "GET" "/api/reports/members?from=2026-12-22&to=2026-12-22"
Invoke-Api "GET" "/api/reports/members?from=2026-12-01"
Invoke-Api "GET" "/api/reports/members?from=2026-12-01&to="
Invoke-Api "GET" "/api/reports/members?from=2026-02-30&to=2026-03-01"
Invoke-Api "GET" "/api/reports/members?from=2026-12-21&to=2026-12-01"
Invoke-Api "GET" "/api/reports/members?from=2026/12/01&to=2026/12/21"

Write-Output "===== REGRESSION: EXISTING CREATE LOAN + 3 ACTIVE LIMIT + STATUS FILTER ====="
Invoke-Api "GET" "/api/loans?status=RETURNED"
Invoke-Api "POST" "/api/loans" '{"memberId":5,"bookId":1,"borrowDate":"2026-12-22"}'
Invoke-Api "POST" "/api/loans" '{"memberId":5,"bookId":2,"borrowDate":"2026-12-22"}'
Invoke-Api "POST" "/api/loans" '{"memberId":5,"bookId":3,"borrowDate":"2026-12-22"}'
Invoke-Api "GET" "/api/loans?memberId=5&status=RESERVED"