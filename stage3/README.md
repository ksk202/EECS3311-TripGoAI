# TripGoAI 

This folder contains the Stage 3 implementation of TripGoAI, including the Java agent, automated tests, KUMA evaluation setup, reports, and evidence.

The original Stage 2 project remains unchanged in the repository root.

## 1. Project Structure

- `src/`  Updated TripGoAI Java source files.
- `eval/`  KUMA evaluation classes and automated tests.
- `pom.xml`  Maven build configuration.
- `course-demo/`  KUMA evaluation scripts, Dockerfile, agent profile, and JAR.
- `reports/` Stage 3 report and Case analysis.
- `evidence/` Shareable evidence for ten official KUMA Cases.

## 2. Requirements

- Java 17 JDK
- Apache Maven
- Docker Desktop
- KUMA SDK (installed automatically in Docker)

A local Maven build requires Java 17 and Maven. The Docker evaluation image includes the Java 17 runtime and Python/KUMA dependencies.

## 3. Build and Automated Tests

Open a terminal in the `stage3` directory.

Run the automated Java tests:

```powershell
mvn clean test
```

Build the application:

```powershell
mvn clean package
```

Codex reported 48 passing Java tests for the final Stage 3 version. Two benchmark tests and three statistical-analysis tests were also reported passing.

## 4. Build the KUMA Docker Image

Open the `course-demo` directory:

```powershell
cd course-demo
```

Build the image:

```powershell
docker build -t java-agent-eval:course .
```

The image uses `my-agent.jar` and `requirement.md`, which are included in `course-demo`.

## 5. Run Local KUMA Preflight

Create a local results directory:

```powershell
New-Item -ItemType Directory -Force -Path ".\results" | Out-Null
```

Configure travel-planning test questions:

```powershell
$env:PREFLIGHT_INPUTS = '["Research attractions in Paris, France.","What information from the previous research is uncertain?"]'
```

Set `OPENAI_API_KEY` securely in your environment.

Run the local preflight:

```powershell
docker run --rm `
  -e PREFLIGHT_INPUTS `
  -e OPENAI_API_KEY `
  --mount "type=bind,source=$($PWD.Path)/results,target=/results" `
  java-agent-eval:course python preflight.py
```

The local preflight checks the Java evaluation protocol, session continuity, and available trace evidence. It does not generate an official KUMA Judge verdict.


## 6. Run Official KUMA Evaluation

Official evaluations require a valid KUMA API key and model configuration.

From `course-demo`, enter the KUMA key securely:

```powershell
$secureKey = Read-Host "KUMA API key" -AsSecureString
$env:KUMA_API_KEY = [System.Net.NetworkCredential]::new('', $secureKey).Password
$env:KUMA_MAX_STEPS = "3"
```

Run the evaluation:

```powershell
docker run --rm `
  -e KUMA_API_KEY `
  -e OPENAI_API_KEY `
  -e KUMA_MAX_STEPS `
  --mount "type=bind,source=$($PWD.Path)/results,target=/results" `
  java-agent-eval:course
```

After evaluation, remove the KUMA key from the PowerShell environment:

```powershell
Remove-Item Env:KUMA_API_KEY -ErrorAction SilentlyContinue
```

Official KUMA evaluation produces a generated Case and Judge report in the local `results` directory.

The original Stage 3 evaluation included ten official Cases, each containing three Inputs.

## 7. Evaluation Results

| Metric | Result |
|---|---:|
| Official KUMA Cases | 10 |
| Cases passed | 1 |
| Cases with issues | 9 |
| Total Judge-reported issues | 18 |
| Evidence gaps | 0 |
| Final Java tests reported passing | 48 |
| Benchmark tests reported passing | 2 |
| Statistical-analysis tests reported passing | 3 |

The Case evidence records strategy ID `coding`, version `1`.

The original official Judge results are preserved separately from subsequent local corrections and regression tests.

## 8. Reports and Evidence

- [Case analyses](reports/KUMA-Case-Details.md)
- [KUMA evidence](evidence/)
- [Course evaluation runner](course-demo/)

The evidence folder contains ten Case directories, each with a shareable Case JSON and Judge JSON.
