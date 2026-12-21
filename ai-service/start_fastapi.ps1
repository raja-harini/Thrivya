# Start THRIVYA FastAPI after verifying the configured PostgreSQL reference catalogue.
# Run this script from an activated env1 PowerShell session.
# This intentionally starts without --reload because the current environment works
# reliably in the direct server process; reload subprocess inheritance is not yet verified.

$ErrorActionPreference = "Stop"
Set-Location -LiteralPath $PSScriptRoot

Write-Host "`n[1/3] Checking Python environment..." -ForegroundColor Cyan
python --version
if ($LASTEXITCODE -ne 0) {
    throw "Python is unavailable. Activate the project's env1 environment first."
}

Write-Host "`n[2/3] Checking THRIVYA_PG_DSN..." -ForegroundColor Cyan
if ([string]::IsNullOrWhiteSpace($env:THRIVYA_PG_DSN)) {
    throw "THRIVYA_PG_DSN is not set in this PowerShell session. Set it before starting FastAPI."
}
Write-Host "THRIVYA_PG_DSN is configured." -ForegroundColor Green

Write-Host "`nRunning read-only reference-data diagnostics..." -ForegroundColor Cyan
python -m scripts.diagnose_reference_data
if ($LASTEXITCODE -ne 0) {
    throw "Reference-data diagnostics failed. FastAPI was not started."
}

Write-Host "`n[3/3] Starting FastAPI without --reload..." -ForegroundColor Cyan
Write-Host "Health endpoint: http://127.0.0.1:8000/v1/health"
Write-Host "Swagger UI:      http://127.0.0.1:8000/docs"
python -m uvicorn main:app --host 127.0.0.1 --port 8000
exit $LASTEXITCODE
