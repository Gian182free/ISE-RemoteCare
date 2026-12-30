# RemoteCare

Multi-agent remote patient monitoring and emergency response simulation where BDI agents coordinate triage, nurse teleconsultations, hospital allocation (Contract Net Protocol), and symbolic care planning (STRIPS / Prolog). Developed for the Intelligent Systems Engineering course at the University of Bologna.

Built with Java 17, Gradle 9.7.1, Jason 3.2.0 (AgentSpeak(L)), and tuProlog 3.3.0 (with Gson 2.6.2 transitively, JUnit 5.10.2, and AssertJ 3.25.3).

## Run and Test

### Prerequisites
- JDK 17 or higher.

### Run the Simulation
```bash
# Default scenario (Linux / macOS)
./gradlew runRemotecareMas

# Stress scenario (Linux / macOS)
./gradlew runRemotecareStress

# Default scenario Windows / PowerShell
.\gradlew.bat runRemotecareMas

# Stress scenario Windows / PowerShell
.\gradlew.bat runRemotecareStress
```
*(Or `gradle run` if Gradle is installed globally.)*

Scenarios, grid settings, fleets, hospitals, staff, and patients are configured via external JSON profiles (`default_config.json`, `stress_config.json`), while seed, tick period, and UI toggle can be passed at startup.

### Run Tests
```bash
# Linux / macOS
./gradlew test

# Windows / MINGW64 (Git Bash)
./gradlew.bat test
```
*(Or `gradle test` if Gradle is installed globally.)*

The automated suite focuses on deterministic components (domain rules, STRIPS planning, RBAC authorization, and clock/clamping behavior), paired with manual validation for multi-agent runtime and the Swing UI.

## How It Works

The simulation models remote monitoring and emergency dispatch on a discrete-tick environment with role-based access control (`RbacPolicy`/`Role`):

1. **Monitoring & Triage**: Active patients (not aboard an ambulance) wear simulated sensors whose vital signs evolve over ticks. A Prolog engine (`tuProlog` + `remotecare_domain.pl`) classifies risk as `GREEN`, `YELLOW`, or `RED`, applying post-stabilization cooldowns and deduplicating alerts at the control center.
2. **Teleconsult or Hospital Negotiation**: `YELLOW` cases are handled remotely by a nurse (`telecheck`) without admission. For `RED` cases, the control center runs a Contract Net Protocol negotiation across hospitals to pick the best offer based on distance and load, then dispatches the nearest free ambulance.
3. **Care Planning & Return**: A forward STRIPS planner (`strips.pl`, DFS up to depth 10) derives a care action sequence toward discharge, while AgentSpeak(L) plans coordinate pickup, hospital drop-off, treatment, discharge, and return home.

## Application Screenshot

![RemoteCare Application](docs/screenshots/screenshot-application.png)