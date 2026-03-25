# SafeP2P

SafeP2P is a desktop peer-to-peer communicator written in Java and JavaFX. It supports encrypted text messaging, encrypted file transfer, contact persistence, trust verification based on public-key fingerprints, and invitation-based onboarding without a central server.

## Repository

- GitHub: https://github.com/Wookie69Land/Scriber

## Project Scope

The application was built as an object-oriented programming project with these goals:

- direct peer-to-peer communication over sockets
- desktop GUI with contact list, chat view, and transferred-files view
- secure text and file exchange
- multithreaded networking so the UI stays responsive
- complete project documentation and Javadocs

## Main Features

- first-launch local peer setup with persisted advertised endpoint
- contact list with presence indicator
- manual contact creation by IP address and port
- invitation flow that lets one peer invite another peer into the contact list
- encrypted text messages
- encrypted file transfer for arbitrary file types
- saved chat history per contact
- saved transferred-file history per contact
- double-click opening of transferred files or their containing folder
- per-instance identity keys stored locally
- trust workflow based on public-key fingerprint comparison
- key mismatch detection for previously trusted contacts

## Security Model

SafeP2P uses hybrid encryption:

- each application instance owns an RSA key pair stored in the user's application-data directory
- each outgoing message or file uses a freshly generated AES session key
- the AES session key is encrypted with the receiver's RSA public key
- the payload itself is encrypted with AES

This gives efficient payload encryption while keeping session-key exchange secure.

### Trust States

- `Unverified`: the peer key is known, but you have not yet confirmed that it belongs to the intended person
- `Trusted`: you compared the fingerprint through a trusted external channel and accepted the key
- `Key mismatch`: a trusted contact now presents a different key, so messaging is blocked until the fingerprint is checked again

Important: fingerprint verification should happen outside this chat, for example in person or over a phone call.

## Technology Stack

- Java 17+
- JavaFX 21
- Maven
- SQLite via `sqlite-jdbc`
- JUnit 5 for automated tests
- Java Cryptography Architecture for RSA and AES

## Project Structure

- `src/main/java/p2p/chat` - application source code
- `src/main/resources/p2p/chat` - JavaFX FXML views
- `src/test/java/p2p/chat` - automated tests
- `RUN.txt` - quick development run instructions
- `TEST_RUN.txt` - manual multi-instance verification guide
- `TEST.md` - automated test instructions
- `PACKAGE.md` - native packaging and installer notes

## Architecture And Class Responsibilities

The application is split into a small number of focused layers.

- `Main` starts the JavaFX application, loads the UI, creates the local key pair, and starts the local peer server.
- `ChatViewController` is the main UI coordinator. It handles contact selection, chat rendering, system notices, invitations, trust prompts, and user actions such as sending messages and files.
- `P2PServer` listens for inbound socket connections from other peers.
- `ClientHandler` processes one inbound connection, decodes the protocol message, decrypts data when needed, and forwards the result to the controller.
- `P2PClient` creates outbound socket connections and sends protocol messages, encrypted text, encrypted files, invitation requests, and invitation responses.
- `SecurityManager` contains cryptographic operations such as RSA key generation, AES key generation, encryption, decryption, key persistence, and fingerprint creation.
- `DatabaseManager` persists contacts, trust state, chat history, and transferred-file history in SQLite.
- `Contact`, `Message`, `EncryptedPayload`, `InvitationPayload`, `InvitationResponsePayload`, `ChatMessageEntry`, and `FileTransferEntry` are lightweight data models used by the UI, persistence, and network layers.

At runtime, each app instance behaves as both:

- a server waiting for inbound peer messages
- a client opening outbound peer connections when the user sends something

This keeps the design peer-to-peer and avoids any central server.

## How To Run

See `RUN.txt` for the shortest development commands.

Typical local launch:

```powershell
mvn javafx:run
```

To start a specific peer port in PowerShell:

```powershell
mvn exec:java "-Dexec.args=12345"
```

To launch several Windows instances automatically:

```powershell
.\run-instances.ps1 -Count 4 -StartPort 12345
```

If execution policy blocks PowerShell scripts:

```powershell
powershell -ExecutionPolicy Bypass -File .\run-instances.ps1 -Count 4 -StartPort 12345
```

## Cross-Platform Run Notes

The current submission path is Maven-based development startup on all major systems.

### Windows

- install JDK 17+
- install Maven
- open PowerShell or Command Prompt in the project root
- run `mvn javafx:run`
- to run multiple peers, use `mvn exec:java "-Dexec.args=12345"`
- when launched without explicit arguments for the first time, the app asks for the local advertised IP/host and listening port, then reuses that profile on later starts

### Linux

- install JDK 17+
- install Maven
- open a terminal in the project root
- run `mvn javafx:run`
- to run multiple peers, use `mvn exec:java -Dexec.args=12345`

On some Linux distributions you may also need JavaFX-related desktop packages already available through the JDK/runtime environment you use.

### macOS

- install JDK 17+
- install Maven
- open Terminal in the project root
- run `mvn javafx:run`
- to run multiple peers, use `mvn exec:java -Dexec.args=12345`

At this stage the app is not yet packaged as native installers. The supported workflow is building and launching through Maven.

## Manual Verification Flow

Recommended functional check:

1. Start two or more instances on different ports.
2. Add contacts manually or send an invitation.
3. Wait for the contact status to turn green.
4. Exchange text messages in both directions.
5. Exchange files in both directions.
6. Verify the fingerprint and mark the key as trusted.
7. Restart the app and confirm that contacts, trust state, chat history, and transferred files are still present.

More detailed manual testing steps are in `TEST_RUN.txt`.

## User Workflow Notes

### Invitations

- peer A opens the invite dialog and enters:
	- the local name that peer A wants to use for peer B
	- peer B's IP or hostname
	- peer B's listening port
- peer B receives an invitation prompt inside the app
- peer B chooses their own local display name for peer A and accepts or rejects the request
- if accepted, both sides save the contact automatically using their own chosen local names

### Trust Verification

- after key discovery, a contact can be unverified, trusted, or marked with a key mismatch
- users should compare fingerprints outside the app, for example in person or over a phone call
- only after matching fingerprints should the key be trusted
- if a trusted key changes later, messaging is blocked until the user verifies the new fingerprint

### File Transfer

- files are sent directly between peers over the same peer-to-peer model as chat messages
- transferred files are recorded per contact
- received or sent file entries appear in the transferred-files panel
- double-clicking an entry opens the file or, if the file is gone, its containing folder

### First-Run Local Setup

- on first normal launch, the app asks for the local peer endpoint to be shared with other users
- this setup includes:
	- advertised IP address or hostname
	- listening port
- the configuration is stored locally and reused on future launches
- development launches can still override the port through command-line arguments

## Automated Tests

Automated tests cover the stable non-UI parts of the project:

- cryptographic helper behavior in `SecurityManagerTest`
- SQLite persistence behavior in `DatabaseManagerTest`

See `TEST.md` for exact commands.

## Current Limitations

- the app is primarily development-run through Maven and is not yet packaged as standalone installers
- presence is based on periodic reachability checks rather than a central presence service
- file and chat transport assume both peers can reach each other directly over the network
- trust decisions still depend on user fingerprint comparison outside the app

## Runtime Data Location

Mutable runtime data is stored in a user-specific application-data directory instead of the installation directory.

- Windows: `%LOCALAPPDATA%/SafeP2P`
- macOS: `~/Library/Application Support/SafeP2P`
- Linux: `~/.local/share/SafeP2P`

This directory contains:

- SQLite databases
- persisted RSA key pairs
- received files
- local peer profile configuration

For testing or custom launch setups, the location can be overridden with the `safep2p.dataDir` system property.

## Contact Status Semantics

- green `ONLINE`: the contact is reachable
- red `OFFLINE`: the contact is not reachable
- orange `AWAY`: the contact is reachable, but the previously trusted key no longer matches and user verification is required before trusting again

## Documentation Notes

- source code is documented with Javadocs in the main networking, persistence, security, bootstrap, and controller classes
- runtime notes for launching and testing are kept in the root documentation files for quick grading and verification

## License Notes

The project uses free libraries available from Maven Central, matching the project requirement to avoid paid dependencies.