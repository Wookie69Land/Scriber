# Automated Test Guide

This project includes JUnit 5 tests for the non-UI core logic.

## What Is Covered

- `SecurityManagerTest`
  - AES encrypt/decrypt round trip
  - RSA encrypt/decrypt round trip
  - persisted RSA key reuse
  - stable public-key fingerprint generation
- `DatabaseManagerTest`
  - saving and loading contacts
  - saving and loading chat history
  - saving and loading transferred-file history

## Prerequisites

- Java JDK 17 or newer
- Apache Maven available on the command line

## Run All Tests

From the project root, run:

```powershell
mvn test
```

If you want a clean rebuild first:

```powershell
mvn clean test
```

## Run One Test Class

To run only the database tests:

```powershell
mvn "-Dtest=DatabaseManagerTest" test
```

To run only the security tests:

```powershell
mvn "-Dtest=SecurityManagerTest" test
```

## Expected Result

Successful execution should end with Maven reporting:

- all tests passed
- `BUILD SUCCESS`

## Notes

- the tests create temporary SQLite database files such as `safep2p-54321.db` and remove them before and after each test
- the tests do not launch the JavaFX GUI

## Manual Multi-Instance Verification

Use this checklist to verify end-to-end behavior of the JavaFX application.

## Prerequisites For Manual Verification

- Java JDK 17 or newer
- Apache Maven available on the command line
- two terminal windows or tabs

## Start Two Instances

If you are using PowerShell, quote the `-Dexec.args=...` value. Otherwise PowerShell may split it incorrectly and Maven may report `Unknown lifecycle phase ".args=..."`.

Start the first instance:

```powershell
mvn exec:java "-Dexec.args=12345"
```

Start the second instance:

```powershell
mvn exec:java "-Dexec.args=12346"
```

You can also start a single default instance with:

```powershell
mvn javafx:run
```

To launch several Windows instances automatically:

```powershell
.\run-instances.ps1 -Count 4 -StartPort 12345
```

If PowerShell blocks script execution:

```powershell
powershell -ExecutionPolicy Bypass -File .\run-instances.ps1 -Count 4 -StartPort 12345
```

## Manual Verification Checklist

1. Add the two peers as contacts using `127.0.0.1` and the opposite listening port.
2. Wait for the status indicator to turn green for each contact.
3. Send text messages in both directions.
4. Compare the public-key fingerprints through a trusted side channel.
5. Mark the key as trusted only if both fingerprints are identical.
6. Send files in both directions.
7. Double-click transferred file entries and confirm that the file or its folder opens.
8. Close both instances and start them again.
9. Confirm that contacts, trust state, chat history, and transferred-file history are still available.

## Trust Verification Expectations

- before trust, a peer can be reachable but still unverified
- after trust, the peer remains trusted and messaging is enabled
- if a trusted key changes later, the application shows a mismatch warning and blocks messaging until verification happens again

When testing several localhost peers at once, use a different listening port for each contact. Incoming peers are matched by listening port as well as IP and key data, so contacts on `127.0.0.1` are kept distinct.