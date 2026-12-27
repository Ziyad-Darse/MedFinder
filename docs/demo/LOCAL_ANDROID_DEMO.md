# Local Android Presentation Demo

This setup runs the Java API and PostgreSQL on the development computer. The
internal Android APK connects to `127.0.0.1:8080` through Android USB reverse
forwarding. Keep the phone connected to that computer while demonstrating.

The `demo-local` APK is a separate Android application (`com.medfinder.mobile.demo`)
and displays a persistent notice that prices and stock are synthetic. Its API
configuration fails closed unless the build explicitly targets the local
loopback API. Do not change the existing EAS `preview` or `production` profiles
for this demo.

## 1. Prepare a separate local database

Do not use Supabase, the production project, or the test database
`medfinder_test`. This guide uses a new local database and role named
`medfinder_demo`.

Start the local PostgreSQL service if it is stopped. In an elevated PowerShell
window:

```powershell
Start-Service postgresql-x64-17
```

Before creating anything, compare the local data-directory system identifier
with the server reached through loopback. Update the data directory if this
PostgreSQL installation uses a different location:

```powershell
$pgBin = "C:\Program Files\PostgreSQL\17\bin"
$pgDataDirectory = "C:\Program Files\PostgreSQL\17\data"
$controlOutput = & "$pgBin\pg_controldata.exe" -D $pgDataDirectory
if ($LASTEXITCODE -ne 0) { throw "Could not read the local PostgreSQL cluster identity." }
$identifierMatch = $controlOutput | Select-String -Pattern 'Database system identifier:\s*(\d+)'
if (-not $identifierMatch) { throw "Could not find the local PostgreSQL system identifier." }
$localSystemIdentifier = $identifierMatch.Matches[0].Groups[1].Value
$serverSystemIdentifier = & "$pgBin\psql.exe" --no-psqlrc --password --tuples-only --no-align `
  --host=127.0.0.1 --port=5432 --username=postgres --dbname=postgres `
  --command="SELECT system_identifier::text FROM pg_control_system();"
if ($LASTEXITCODE -ne 0) { throw "Could not verify the local loopback PostgreSQL cluster." }
$serverSystemIdentifier = ($serverSystemIdentifier -join "").Trim()
if ($serverSystemIdentifier -ne $localSystemIdentifier) {
  throw "Loopback PostgreSQL does not match this computer's local cluster. Stop; do not create the demo database."
}
```

Only continue if the identifiers match. The PostgreSQL administrator password is
entered interactively and is not stored in this repository:

```powershell
& "$pgBin\createuser.exe" --host=127.0.0.1 --port=5432 --username=postgres --pwprompt medfinder_demo
if ($LASTEXITCODE -ne 0) { throw "Could not create the local demo role." }
& "$pgBin\createdb.exe" --host=127.0.0.1 --port=5432 --username=postgres `
  --owner=medfinder_demo medfinder_demo
if ($LASTEXITCODE -ne 0) { throw "Could not create the local demo database." }
& "$pgBin\psql.exe" --no-psqlrc --password --host=127.0.0.1 --port=5432 `
  --username=medfinder_demo --dbname=medfinder_demo `
  --file="docs\database-design\schema.sql"
if ($LASTEXITCODE -ne 0) { throw "Could not initialize the local demo schema." }
```

This is a fresh database, so apply the canonical schema only. The additive
prototype migration and Supabase RPC/RLS scripts are not needed by the Java
backend. Never apply the demo schema commands to a hosted database.

## 2. Run the Java API using explicit local settings

The installed JDK is Java 22 while the project targets Java 25. Compile this
local run with the compiler-release override; it does not change `pom.xml`:

```powershell
.\mvnw.cmd -Dmaven.compiler.release=22 -DskipTests compile
```

In the same PowerShell process that will run the server, set all database
settings explicitly. Do not copy values from `.env`. Enter the dedicated local
demo-role password when prompted:

```powershell
$env:DB_HOST = "127.0.0.1"
$env:DB_PORT = "5432"
$env:DB_NAME = "medfinder_demo"
$env:DB_USER = "medfinder_demo"
$env:DB_PASSWORD = Read-Host "Local medfinder_demo role password"
$env:DB_SSLMODE = "disable"
$env:API_HOST = "127.0.0.1"
$env:API_PORT = "8080"
$secretBytes = New-Object byte[] 32
$rng = [Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($secretBytes)
$env:API_TOKEN_SECRET = [Convert]::ToBase64String($secretBytes)
$rng.Dispose()
```

Start the API from the repository root, using the locally cached dependency JARs:

```powershell
$pgJar = "$env:USERPROFILE\.m2\repository\org\postgresql\postgresql\42.7.4\postgresql-42.7.4.jar"
$gsonJar = "$env:USERPROFILE\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
java -cp "target\classes;$pgJar;$gsonJar" com.medfinder.api.ApiServer
```

Keep this terminal open. In another terminal, verify the local health endpoint:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8080/api/health"
```

## 3. Build and connect the Android demo APK

Build locally from `mobile/`; this keeps source code and local configuration
off a hosted build service. The profile values are also defined in `eas.json`
for repeatable local configuration:

```powershell
$env:EXPO_PUBLIC_DEMO_MODE = "true"
$env:EXPO_PUBLIC_API_URL = "http://127.0.0.1:8080"
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
& ".\node_modules\.bin\expo.cmd" prebuild --platform android --no-install
if ($LASTEXITCODE -ne 0) { throw "Could not generate the Android project." }
Push-Location android
& ".\gradlew.bat" assembleRelease
$buildExitCode = $LASTEXITCODE
Pop-Location
if ($buildExitCode -ne 0) { throw "Could not build the demo APK." }
```

The generated APK is at
`mobile\android\app\build\outputs\apk\release\app-release.apk`. It has a
distinct app name/package and does not change the normal preview or production
API settings. The demo release uses the local debug signing configuration and
is for internal presentation only, not store distribution.

Connect and authorize the Android phone over USB. In PowerShell:

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices
& $adb reverse tcp:8080 tcp:8080
& $adb install -r ".\android\app\build\outputs\apk\release\app-release.apk"
```

Launch **MedFinder Demo**. The phone must remain
connected to the same computer, and the Java API and local database must remain
running. Demo-profile cleartext HTTP is limited to this local build; do not use
this profile for a public or production release.

## 4. Create the synthetic presentation data

Use the app itself so the same customer, pharmacy, inventory, and reservation
routes used in the presentation are exercised:

1. Register one customer with a synthetic username/email and a locally chosen
   password.
2. Sign out; register one pharmacy owner with synthetic details and a clear
   name such as **MedFinder Demo Pharmacy**.
3. In the pharmacy catalog, create several medicines, for example:
   - Paracetamol 500 mg — ETB 45.00, stock 20
   - Amoxicillin 500 mg — ETB 120.00, stock 10
   - ORS sachet — ETB 25.00, stock 30
4. Use the pharmacy inventory UI to add the catalog items with those prices and
   quantities. The persistent demo banner identifies every displayed price and
   stock quantity as synthetic.
5. Sign out and log in as the customer. Search for one of the demo medicines
   and reserve two units.
6. Sign out and log in as the pharmacy. Open incoming reservations and approve
   the request; verify the status changes and the approved quantity is deducted
   from stock.
7. Create another reservation and reject it to demonstrate the second status
   transition. Verify its status from the customer reservation screen.

Keep the demo passwords outside the repository and do not reuse real account
credentials. The fresh schema is empty, so the demo accounts and catalog data
are synthetic local records only.

## 5. Reset and stop

Stop the Java API with Ctrl+C and remove USB forwarding when finished:

```powershell
& $adb reverse --remove tcp:8080
```

The local demo database persists for the next presentation. If it must be
recreated, repeat the local cluster identity comparison first and use only the
`medfinder_demo` database. Do not reset or repurpose `medfinder_test`.
