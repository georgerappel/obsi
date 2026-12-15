# Spec Delta: OBSI CLI

## Purpose

Defines the Java 25 command-line interface, offline build and run scripts, machine-readable stdout/stderr JSON output contracts, exit status codes, and external snapshot source port abstraction.

## ADDED Requirements

### Requirement: Offline Maven build and CLI execution
The repository root SHALL provide `pom.xml`, `mvnw`, Maven wrapper files, and executable `./build.sh` and `./run.sh` scripts targeting Java 25 such that running `./build.sh` builds a runnable JAR and verifies tests, and `./run.sh <json-path>` or `./run.sh --new-ped <json-path>` runs offline using only Java 25 and locally packaged dependencies.

#### Scenario: Baseline CLI invocation
- **WHEN** `./run.sh data/sample-input.json` is executed after `./build.sh`
- **THEN** the CLI computes baseline OBSI, prints one JSON object to `stdout`, prints nothing to `stderr`, and exits with code `0`

#### Scenario: Adaptive PED CLI invocation
- **WHEN** `./run.sh --new-ped data/new-ped.json` is executed after `./build.sh`
- **THEN** the CLI applies the adaptive `--new-ped` policy, prints one JSON object to `stdout`, and exits with code `0`

### Requirement: Machine-readable output and failure streams
On success, the CLI SHALL emit one JSON object on `stdout` (`index`, `calculationTime`, `status: "published"`, `value`, and `metadata` with `utilizedDepth` and `excludedExchanges`). On failure, the CLI SHALL emit nothing on `stdout`, emit one failure JSON object on `stderr` (`index`, nullable `calculationTime`, `status: "failed"`, `reason`), and exit non-zero.

#### Scenario: Calculation failure outputs JSON to stderr
- **WHEN** a snapshot fails screening, uncrossing, depth crossing, or file/JSON parsing
- **THEN** `stdout` is empty, `stderr` contains the structured failure JSON object, and the process exits non-zero

### Requirement: Abstracted snapshot input source
Snapshot retrieval SHALL be defined behind an input port abstraction accepting a source descriptor/location so local filesystem reading is one adapter implementation and future sources (such as S3 or HTTP URLs) can be plugged in without modifying domain or application calculation services.

#### Scenario: Local file source adapter
- **WHEN** a local file path is supplied to the CLI
- **THEN** the local file `SnapshotSource` adapter reads and hands off the payload to the application service without leaking filesystem APIs into domain models or calculation logic
