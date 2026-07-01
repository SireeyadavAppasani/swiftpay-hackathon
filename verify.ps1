# SwiftPay P2P System Verification Script (PowerShell)

Write-Host "==============================================" -ForegroundColor Cyan
Write-Host "     SwiftPay Verification Test Runner        " -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan

$GatewayUrl = "http://localhost:8080"
$LedgerUrl = "http://localhost:8081"

# Helper to format JSON outputs
function Show-Json ($response) {
    try {
        $response | ConvertFrom-Json | ConvertTo-Json -Depth 5
    } catch {
        $response
    }
}

# 1. Check Initial Balances
Write-Host "`n1. Verifying initial balances on Ledger Service..." -ForegroundColor Yellow
$user1Bal = Invoke-RestMethod -Uri "$LedgerUrl/v1/accounts/user1/balance" -Method Get
$user2Bal = Invoke-RestMethod -Uri "$LedgerUrl/v1/accounts/user2/balance" -Method Get
Write-Host "user1 balance: $($user1Bal.balance) $($user1Bal.currency)" -ForegroundColor Green
Write-Host "user2 balance: $($user2Bal.balance) $($user2Bal.currency)" -ForegroundColor Green

# 2. Submit Valid Payment (user1 -> user2: 150 USD)
Write-Host "`n2. Initiating valid payment (user1 -> user2: 150.00 USD)..." -ForegroundColor Yellow
$txId = [System.Guid]::NewGuid().ToString()
$payload = @{
    transactionId = $txId
    senderId      = "user1"
    receiverId    = "user2"
    amount        = 150.00
    currency      = "USD"
} | ConvertTo-Json

$initResponse = Invoke-WebRequest -Uri "$GatewayUrl/v1/payments" -Method Post -Body $payload -ContentType "application/json"
Write-Host "Gateway response status: $($initResponse.StatusCode)" -ForegroundColor Green
Show-Json $initResponse.Content

# 3. Wait for Kafka to process asynchronous ledger updates
Write-Host "`n3. Waiting 2 seconds for Kafka asynchronous processor..." -ForegroundColor Yellow
Start-Sleep -Seconds 2

# 4. Check Transaction Status
Write-Host "`n4. Querying Gateway status of transaction $txId..." -ForegroundColor Yellow
$statusResponse = Invoke-RestMethod -Uri "$GatewayUrl/v1/payments/$txId" -Method Get
Write-Host "Transaction Status: $($statusResponse.status)" -ForegroundColor Green
Show-Json ($statusResponse | ConvertTo-Json)

# 5. Verify Balances were updated
Write-Host "`n5. Verifying new balances on Ledger Service..." -ForegroundColor Yellow
$user1New = Invoke-RestMethod -Uri "$LedgerUrl/v1/accounts/user1/balance" -Method Get
$user2New = Invoke-RestMethod -Uri "$LedgerUrl/v1/accounts/user2/balance" -Method Get
Write-Host "user1 balance (expected 850.00): $($user1New.balance)" -ForegroundColor Green
Write-Host "user2 balance (expected 650.00): $($user2New.balance)" -ForegroundColor Green

# 6. Check Transaction History for user1
Write-Host "`n6. Checking user1 transaction history logs..." -ForegroundColor Yellow
$historyResponse = Invoke-WebRequest -Uri "$LedgerUrl/v1/accounts/user1/history" -Method Get
Show-Json $historyResponse.Content

# 7. Test Idempotency (Re-send identical payment)
Write-Host "`n7. Testing Idempotency (submitting transaction $txId again)..." -ForegroundColor Yellow
try {
    Invoke-WebRequest -Uri "$GatewayUrl/v1/payments" -Method Post -Body $payload -ContentType "application/json"
    Write-Host "ERROR: Allowed duplicate transaction!" -ForegroundColor Red
} catch {
    Write-Host "SUCCESS: Idempotency rejected request. Status Code: $($_.Exception.Response.StatusCode)" -ForegroundColor Green
    Show-Json (New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())).ReadToEnd()
}

# 8. Test Insufficient Funds (user4 has 0.00 balance)
Write-Host "`n8. Testing Insufficient Funds (user4 -> user2: 50.00 USD)..." -ForegroundColor Yellow
$failTxId = [System.Guid]::NewGuid().ToString()
$failPayload = @{
    transactionId = $failTxId
    senderId      = "user4"
    receiverId    = "user2"
    amount        = 50.00
    currency      = "USD"
} | ConvertTo-Json

try {
    Invoke-WebRequest -Uri "$GatewayUrl/v1/payments" -Method Post -Body $failPayload -ContentType "application/json"
    Write-Host "ERROR: Allowed payment with insufficient funds!" -ForegroundColor Red
} catch {
    Write-Host "SUCCESS: Rejected payment. Status Code: $($_.Exception.Response.StatusCode)" -ForegroundColor Green
    Show-Json (New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())).ReadToEnd()
}

# 9. Verify Real-time Analytics Volume (Service C)
Write-Host "`n9. Verifying real-time aggregated volume metrics (Service C)..." -ForegroundColor Yellow
$analyticsResponse = Invoke-WebRequest -Uri "$LedgerUrl/v1/analytics/volume" -Method Get
Show-Json $analyticsResponse.Content

Write-Host "`n==============================================" -ForegroundColor Cyan
Write-Host "             Verification Complete            " -ForegroundColor Cyan
Write-Host "==============================================" -ForegroundColor Cyan
