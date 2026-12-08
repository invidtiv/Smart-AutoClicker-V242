# Publish a new Klick'r APK

Use this procedure for each new version of the Smart-AutoClicker-II fork.
Use the primary checkout of the branch that contains the release changes.
For versions on `IntentEntry`, do not build from `master` unless it already
contains the version you intend to release. Use the same signed APK for
BSHome, Telegram delivery, and LDFleet.

## 1. Build and verify

1. Increase `versionCode` and `versionName` in
   [smartautoclicker/build.gradle.kts](../smartautoclicker/build.gradle.kts).
2. Use JDK 21, the Android SDK, and the NDK version in
   [libs.versions.toml](../gradle/libs.versions.toml). Add `apksigner.bat` from
   the Android SDK Build Tools to `PATH`.
3. Use the fork's release keystore at `smartautoclicker/smartautoclicker.jks`.
   To update an existing installation, use the same release signing key.
   Supply the signing values from the station's private configuration through
   the Gradle project properties `signingStorePassword`, `signingKeyAlias`, and
   `signingKeyPassword`. Gradle also accepts the corresponding
   `ORG_GRADLE_PROJECT_<property>` environment variables. Do not commit the
   keystore or its credentials.
4. Run these commands in PowerShell from the repository root. Stop if a command
   fails. The test command is the one used by the
   [Android JVM test workflow](../.github/workflows/execute-tests.yml).

   ```powershell
   .\gradlew.bat testFDroidDebugUnitTest
   if ($LASTEXITCODE -ne 0) { throw 'Android JVM tests failed.' }
   .\gradlew.bat :smartautoclicker:assembleFDroidRelease '-PrandomizeAppId=false' '-PabiFilters='
   if ($LASTEXITCODE -ne 0) { throw 'Release APK build failed.' }
   ```

5. Select the universal APK from Gradle's output metadata and verify its
   signature. Do not use a debug APK, an ABI-specific APK, or a Play Store APK.
   Check that the version name and signing certificate are correct. To check
   update compatibility, install the APK over the previous release on a test
   emulator with `adb -s SERIAL install -r "$source"` and start the app.

   ```powershell
   $outputDir = 'smartautoclicker/build/outputs/apk/fDroid/release'
   $metadata = Get-Content -Raw -LiteralPath "$outputDir/output-metadata.json" -ErrorAction Stop |
       ConvertFrom-Json -ErrorAction Stop
   $universal = @($metadata.elements | Where-Object { $_.type -eq 'UNIVERSAL' })
   if ($metadata.applicationId -cne 'com.buzbuz.smartautoclicker' -or
       $metadata.variantName -cne 'fDroidRelease' -or $universal.Count -ne 1) {
       throw 'Expected one universal F-Droid release APK for com.buzbuz.smartautoclicker.'
   }
   $source = (Resolve-Path -LiteralPath (Join-Path $outputDir $universal[0].outputFile) -ErrorAction Stop).Path
   apksigner.bat verify --print-certs "$source"
   if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed.' }
   $universal | Select-Object versionName, versionCode, outputFile
   ```

## 2. Name the APK and prepare Telegram delivery

Keep the filename pattern `smartautoclicker-VERSION.apk`. BSHome requires a
dotted numeric version. For example, use `4.1.3` as-is, or use `4.1.2.1` for
Android version `4.1.2-fork1`. The file version must be higher than the last
published file version. This name does not change the Android version.

In the same PowerShell session, copy the verified APK and record its SHA-256:

```powershell
$version = Read-Host 'Dotted numeric release version for the filename'
if ($version -cnotmatch '^[0-9]{1,9}(\.[0-9]{1,9}){1,5}$') {
    throw 'Use a dotted numeric release version.'
}
$releaseDir = 'smartautoclicker/build/distribution'
New-Item -ItemType Directory -Force -Path $releaseDir -ErrorAction Stop | Out-Null
$name = "smartautoclicker-$version.apk"
$apk = Join-Path $releaseDir $name
Copy-Item -LiteralPath $source -Destination $apk -ErrorAction Stop
$sha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk -ErrorAction Stop).Hash.ToLowerInvariant()
Set-Content -LiteralPath "$apk.sha256" -Value "$sha256 *$name`n" -NoNewline -Encoding ascii -ErrorAction Stop
"$sha256  $name"
```

On BSHome `/file-upload`, check that the app is followed and that the recipient
is enabled in **App updates**. For the first release of this app entry, register
the final filename with **Announce first release** before you publish.

## 3. Check the local SHA-256

Open Git Bash at the repository root. Replace `VERSION` with the dotted
version from step 2. Use the same Git Bash session for steps 3–5.

```bash
cd smartautoclicker/build/distribution
host=bsdev@vmi2916953.tail652dda.ts.net
apk=smartautoclicker-VERSION.apk
publisher=/home/bsdev/BS/Bshome/scripts/publish_fileserver_apk.py
sha256sum --check "./$apk.sha256"
```

Continue only if the result shows `OK` for that APK.

## 4. Stage the APK

Use the station's existing SSH access over Tailscale. If SSH does not know
the Tailscale host name, replace the first line below with
`ssh_opts=(-o BatchMode=yes -o HostKeyAlias=212.47.64.174)`. This uses the
existing verified key for the same server.

```bash
ssh_opts=(-o BatchMode=yes)
stage=$(ssh "${ssh_opts[@]}" "$host" 'mktemp -d "$HOME/bshome-release.XXXXXXXX"') &&
  scp "${ssh_opts[@]}" "./$apk" "$host:$stage/"
```

Continue only if both commands succeed.

## 5. Publish to BSHome

Use one of these options. Do not change the filename between destinations.
The publisher does not overwrite a filename that already exists.

**Default Telegram message:**

```bash
ssh "${ssh_opts[@]}" "$host" "python3 '$publisher' '$stage/$apk'"
```

**Short note:**

```bash
ssh "${ssh_opts[@]}" "$host" "python3 '$publisher' '$stage/$apk' --comment 'This release corrects an error when you start a scenario.'"
```

**Note from a file:** Save `release-notes.txt` in the distribution directory.
Use UTF-8 plain text and ASD-STE100. Use this option for multiple lines or
quotes in the note.

```bash
scp "${ssh_opts[@]}" ./release-notes.txt "$host:$stage/" &&
  ssh "${ssh_opts[@]}" "$host" "python3 '$publisher' '$stage/$apk' --comment-file '$stage/release-notes.txt'"
```

A blank note uses the default message. BSHome keeps the note private and
associates it with this APK only.

## 6. Verify publication and Telegram delivery

- Check the published path, SHA-256, and message type in the publisher output.
  The published SHA-256 must match the value recorded in step 2.
- After the worker completes its stability scans and any Telegram cooldown
  ends, check **Recent deliveries**. The intended recipient's row for this
  APK must show `sent` with a message ID.

## 7. Deploy the same APK to LDFleet and commit

After you confirm the BSHome SHA-256, run this in PowerShell from the repository
root. Enter the file version from step 2 and the SHA-256 from the BSHome publisher.
The command checks the local APK against that hash before it uploads.

The command checks the Process, User, and Machine scopes for `LDFLEET_TOKEN`,
in that order. If all three are empty, use the secure secret prompt and load the
token into the deploy process only. The command passes the authorization header
to curl through standard input.

```powershell
& {
    $version = Read-Host 'Dotted numeric release version for the filename'
    if ($version -cnotmatch '^[0-9]{1,9}(\.[0-9]{1,9}){1,5}$') {
        throw 'Use the dotted numeric release version from step 2.'
    }
    $apk = (Resolve-Path -LiteralPath "smartautoclicker/build/distribution/smartautoclicker-$version.apk" -ErrorAction Stop).Path
    $publishedSha256 = (Read-Host 'SHA-256 from the BSHome publisher').Trim()
    $localSha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk -ErrorAction Stop).Hash
    if ($localSha256 -ne $publishedSha256) {
        throw 'The local APK SHA-256 does not match the BSHome SHA-256.'
    }

    $ldfleetToken = $env:LDFLEET_TOKEN
    foreach ($scope in 'User', 'Machine') {
        if ([string]::IsNullOrWhiteSpace($ldfleetToken)) {
            $ldfleetToken = [Environment]::GetEnvironmentVariable('LDFLEET_TOKEN', $scope)
        }
    }
    if ([string]::IsNullOrWhiteSpace($ldfleetToken)) {
        throw 'LDFLEET_TOKEN is required to deploy the APK.'
    }

    $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
    $response = "Authorization: Bearer $ldfleetToken" | curl.exe --silent --show-error --fail-with-body `
        -H '@-' `
        -F "file=@$apk" `
        -F 'deploy=true' `
        'http://100.106.93.16:8790/api/apks'
    if ($LASTEXITCODE -ne 0) {
        throw "LDFleet deployment failed (curl exit $LASTEXITCODE): $response"
    }
    $deployment = $response | ConvertFrom-Json -ErrorAction Stop
    if ($deployment.deployed -isnot [bool] -or -not $deployment.deployed) {
        throw "LDFleet did not report deployed: true. Response: $response"
    }
    $response
}
```

After LDFleet reports `"deployed": true` and Telegram delivery is confirmed,
commit the release changes. Include the exact APK filename and SHA-256 in
the commit message.
