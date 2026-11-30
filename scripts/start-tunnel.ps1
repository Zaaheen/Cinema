# Starts a temporary Cloudflare Quick Tunnel to the loopback Vite server.
# The hostname is discovered before Vite starts so Vite can allow that exact Host.
$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$frontendDirectory = Join-Path $repoRoot 'frontend'
$cloudflared = Get-Command cloudflared -ErrorAction Stop
$npm = Get-Command npm.cmd -ErrorAction Stop

if (-not (Test-Path (Join-Path $frontendDirectory 'node_modules'))) {
    throw 'frontend/node_modules is missing. Run npm ci in frontend first.'
}

$errorLog = New-TemporaryFile
$outputLog = New-TemporaryFile
$tunnel = $null
$oldTunnelHost = $env:TUNNEL_HOST
$oldApiBaseUrl = $env:VITE_API_BASE_URL
$locationPushed = $false

try {
    $tunnel = Start-Process -FilePath $cloudflared.Source `
        -ArgumentList @('tunnel', '--url', 'http://127.0.0.1:5173') `
        -RedirectStandardError $errorLog.FullName `
        -RedirectStandardOutput $outputLog.FullName `
        -WindowStyle Hidden -PassThru

    $tunnelHost = $null
    for ($attempt = 0; $attempt -lt 90; $attempt++) {
        $logText = [string](Get-Content -LiteralPath $errorLog.FullName -Raw -ErrorAction SilentlyContinue) +
                   [string](Get-Content -LiteralPath $outputLog.FullName -Raw -ErrorAction SilentlyContinue)
        if ($tunnel.HasExited) {
            throw 'cloudflared exited before producing a Quick Tunnel URL. Check network access and cloudflared configuration.'
        }
        # The failure log may mention api.trycloudflare.com; that is not a tunnel hostname.
        $match = [regex]::Match($logText, 'https://((?!api\.)[a-z0-9-]+\.trycloudflare\.com)(?:/|\s|$)', 'IgnoreCase')
        if ($match.Success) {
            $tunnelHost = $match.Groups[1].Value.ToLowerInvariant()
            break
        }
        Start-Sleep -Milliseconds 500
    }

    if (-not $tunnelHost) {
        throw 'Timed out waiting for a Quick Tunnel URL from cloudflared.'
    }

    $env:TUNNEL_HOST = $tunnelHost
    $env:VITE_API_BASE_URL = '/api/v1'
    Write-Host "Website: https://$tunnelHost"
    Write-Host "CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173,https://$tunnelHost"
    Write-Host "VNPAY_RETURN_URL=https://$tunnelHost/api/v1/payments/vnpay/return"
    Write-Host "VNPAY_FRONTEND_RESULT_URL=https://$tunnelHost/payment/result"
    Write-Host "VNPAY Sandbox IPN URL: https://$tunnelHost/api/v1/payments/vnpay/ipn"
    Write-Host 'Start or restart the IntelliJ backend with PORT=8081, SERVER_ADDRESS=127.0.0.1 and JWT_REFRESH_COOKIE_SECURE=true.'
    Write-Host 'Vite is starting now; press Ctrl+C here to stop the website and tunnel.'

    Push-Location $frontendDirectory
    $locationPushed = $true
    & $npm.Source run dev -- --host 127.0.0.1 --port 5173 --strictPort
    if ($LASTEXITCODE -ne 0) {
        throw "Vite exited with code $LASTEXITCODE."
    }
}
finally {
    if ($locationPushed) { Pop-Location }
    $env:TUNNEL_HOST = $oldTunnelHost
    $env:VITE_API_BASE_URL = $oldApiBaseUrl
    if ($tunnel -and -not $tunnel.HasExited) {
        Stop-Process -Id $tunnel.Id -ErrorAction SilentlyContinue
    }
    Remove-Item -LiteralPath $errorLog.FullName, $outputLog.FullName -ErrorAction SilentlyContinue
}
