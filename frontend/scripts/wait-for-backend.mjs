const backendTarget = process.env.DEV_BACKEND_TARGET || 'http://127.0.0.1:8081'
const waitMs = Number(process.env.DEV_BACKEND_WAIT_MS || 90_000)

if (!Number.isSafeInteger(waitMs) || waitMs < 1) {
  console.error('DEV_BACKEND_WAIT_MS must be a positive number of milliseconds')
  process.exit(1)
}

let healthUrl
try {
  healthUrl = new URL('/actuator/health', backendTarget)
} catch {
  console.error('DEV_BACKEND_TARGET must be a valid backend URL')
  process.exit(1)
}

const deadline = Date.now() + waitMs
console.log(`Waiting for backend at ${healthUrl} ...`)

let ready = false
while (Date.now() < deadline) {
  try {
    const response = await fetch(healthUrl, { signal: AbortSignal.timeout(2_000) })
    if (response.ok) {
      console.log('Backend is ready')
      ready = true
      break
    }
  } catch {
    // The backend may still be starting; retry until the deadline.
  }

  await new Promise((resolve) => setTimeout(resolve, Math.min(1_000, Math.max(0, deadline - Date.now()))))
}

if (!ready) {
  console.error(`Backend did not become ready at ${healthUrl}. Start Spring Boot and check its startup log.`)
  process.exitCode = 1
}
