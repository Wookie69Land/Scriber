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
- manual end-to-end UI and multi-instance verification is documented in `TEST_RUN.txt`