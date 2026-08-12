# Solutions Engineer Technical Assignment — HyperExecute

Submission for the TestMu AI / LambdaTest Solutions Engineer assignment.
Base project: [LambdaTest/testng-selenium-hyperexecute-sample](https://github.com/LambdaTest/testng-selenium-hyperexecute-sample).

## What's in this repo

| Path | What it is |
| --- | --- |
| `hyperexecute.yaml` | **The YAML you run.** Task 1 fixes + Task 2 env var + Task 3 retry config, with inline comments on every change. |
| `submission/broken-original.yaml` | The broken YAML exactly as given, kept for diffing. |
| `submission/task1-fixed-only.yaml` | Task 1 in isolation — only the bugs fixed, no Task 2/3 additions. |
| `src/test/java/Test5.java` | Task 2 — reads `ENVIRONMENT` inside a test and prints it. |
| `src/test/java/Test6.java` | Task 3 — deterministic hard assertion failure for the retry demo. |
| `xml/testng_win.xml` | Added `Test_5_Env` and `Test_6_Retry` suite entries so discovery picks them up. |
| `submission/task4/` | Task 4 sample log, commands, and real captured output. |

## How to run

```bash
export LT_USERNAME="<username>"
export LT_ACCESS_KEY="<access key>"
./hyperexecute --config hyperexecute.yaml --download-artifacts
```

---

## Task 1 — Fix the broken YAML

Two of these are hard parse errors. The HyperExecute CLI rejects the file before it
uploads anything, so nothing else in the file is even reachable until they're fixed —
which is why the job gives no useful output at first.

### 1. `env` was not a mapping — **parse error**

```yaml
env: TOKEN: anvdegtod-asdaasda0asda-asda     # broken
```

A YAML key can hold a scalar or a nested block, not a second `key: value` pair on the
same line. Confirmed with a parser:

```
mapping values are not allowed here
  in "<unicode string>", line 8, column 11:
    env: TOKEN: anvdegtod-asdaasda0asda-asda
              ^
```

Fix — `env` becomes a block:

```yaml
env:
  TOKEN: ${TOKEN}
```

### 2. `retryOnFailure` was indented by one space — **parse error**

```yaml
 retryOnFailure: true     # broken: leading space
maxRetries: 1
```

One leading space makes it a child of nothing — it's at an indentation level no parent
opened. Same parser error class, at that line:

```
mapping values are not allowed here
  in "<unicode string>", line 3, column 16:
     retryOnFailure: true
                   ^
```

Fix: unindent to column 0 so it's a top-level key. Worth noting the practical effect —
even if this parsed, retries would have been silently off, and Task 3 depends on it.

### 3. `conCurrency` — wrong casing, key silently ignored

```yaml
conCurrency: 1     # broken
concurrency: 4     # fixed
```

HyperExecute keys are case-sensitive. `conCurrency` matches nothing, so the setting is
dropped and concurrency falls back to the default. With `autosplit: true` that's the
difference between the suite fanning out across VMs and crawling through one at a time.
This is the nastiest of the eight because it produces no error — just a slow job.

> Set this to your account's parallel-session limit. On a free trial that may be 1 or 2;
> extra tasks queue rather than fail.

### 4. `mode: dynamic` — deprecated discovery mode

```yaml
testDiscovery:
  mode: dynamic     # broken
  mode: remote      # fixed
```

Per the [YAML deep-dive docs](https://www.lambdatest.com/support/docs/deep-dive-into-hyperexecute-yaml/),
the modes are now `local` (discovery runs on the machine running the CLI) and `remote`
(discovery runs on a HyperExecute VM); `dynamic` is deprecated in favour of `remote`.
`remote` is the right choice here anyway: the discovery command is a
`grep | awk | sed` chain over `xml/testng_win.xml`, and running it on the VM means it
doesn't depend on the developer's local shell, and the dependency cache is built once in
the discovery task and shared with every execution task.

### 5. No `runtime` block

```yaml
runtime:
  language: java
  version: 11
```

`pom.xml` sets `maven.compiler.source/target` to 11. Without pinning the runtime you take
whatever JDK the image defaults to, which is how you get a compile failure that has
nothing to do with your tests.

### 6. `pre` step resolved into the wrong Maven repo

```yaml
- mvn dependency:resolve                                # broken
- mvn -Dmaven.repo.local=./.m2 dependency:resolve       # fixed
```

`testRunnerCommand` passes `-Dmaven.repo.local=./.m2`, but the pre step didn't — so the
warm-up populated the default `~/.m2` and the test run then re-downloaded everything into
`./.m2`. The pre step wasn't just useless, it doubled the dependency download.

### 7. No cache configuration

```yaml
cacheKey: '{{ checksum "pom.xml" }}'
cacheDirectories:
  - .m2
```

This is what makes resolving into `./.m2` pay off — the directory is cached and reused
across runs, keyed on `pom.xml`, so the cache invalidates exactly when dependencies
change. Without it every task re-downloads from scratch.

### 8. A hardcoded credential

`TOKEN: anvdegtod-asdaasda0asda-asda` was committed in plain text. Even as a dummy value
it's the wrong pattern. The fixed YAML references `${TOKEN}` instead.

> **Flagging honestly:** the docs confirm the `env:` block syntax and show `${var}`
> interpolation in *commands*, but they don't explicitly document `${VAR}` interpolation
> *inside* `env:` values. If it doesn't resolve on your account, drop the key from the
> YAML and inject the secret through the HyperExecute dashboard's secrets store or the
> CLI environment instead. Either way it does not belong in the file.

### Verification

```
$ python3 -c "import yaml; print(list(yaml.safe_load(open('hyperexecute.yaml'))))"
['version', 'runson', 'autosplit', 'concurrency', 'runtime', 'env', 'cacheKey',
 'cacheDirectories', 'pre', 'testDiscovery', 'testRunnerCommand', 'retryOnFailure',
 'maxRetries', 'jobLabel']

$ grep 'test name' xml/testng_win.xml | awk '{print$2}' | sed 's/name=//g' | sed 's/\x3e//g'
"Test_1"
"Test_2"
"Test_3"
"Test_4"
"Test_5_Env"
"Test_6_Retry"
```

The file parses and discovery returns all six suite entries, including the two added for
Tasks 2 and 3.

**Evidence:** _[screenshot / job link — see "Still to do" below]_

---

## Task 2 — Environment variables

### Defined in the YAML

```yaml
env:
  ENVIRONMENT: staging
```

### Printed in the pre steps

```yaml
pre:
  - echo "[pre-step] ENVIRONMENT = $env:ENVIRONMENT"
```

`runson: win`, and the docs state that HyperExecute runs commands on a Windows VM in
PowerShell by default. So the syntax is `$env:ENVIRONMENT` — a Bash-style
`echo $ENVIRONMENT` would print an empty string here. (The backtick escapes already in
`testRunnerCommand` are the other tell that this file is PowerShell-targeted.)

### Read inside a test case

[`src/test/java/Test5.java`](../src/test/java/Test5.java):

```java
@Test(description = "Task 2: print the ENVIRONMENT variable defined in hyperexecute.yaml")
public void test5_print_environment_variable() {
    String environment = System.getenv("ENVIRONMENT");

    System.out.println("[test-execution] ENVIRONMENT = " + environment);

    Assert.assertNotNull(environment,
            "ENVIRONMENT was not visible to the test JVM. Check that the `env:` block in "
                    + "hyperexecute.yaml is a mapping and that the key name matches exactly.");
}
```

The test deliberately opens no WebDriver session. What's being proved is that a
YAML-declared variable reached the test JVM; adding a browser would only add grid latency
and a second possible reason for the test to go red. It's wired into the suite as
`<test name="Test_5_Env">` in `xml/testng_win.xml` so discovery picks it up as its own task.

**Expected log lines** — `[pre-step] ENVIRONMENT = staging` in the pre-step output, and
`[test-execution] ENVIRONMENT = staging` in the execution output.

**Local verification** (run before submitting, to confirm the read path works independently
of HyperExecute):

```
$ ENVIRONMENT=staging java -cp "testng.jar:jcommander.jar:slf4j-api.jar:out" \
    org.testng.TestNG -testclass Test5,Test6
[test-execution] ENVIRONMENT = staging
```

**Evidence:** _[log screenshot — see "Still to do"]_

---

## Task 3 — Force a failure and configure retries

### The intentional failure

[`src/test/java/Test6.java`](../src/test/java/Test6.java):

```java
@Test(description = "Task 3: deterministic hard assertion failure to demonstrate retryOnFailure")
public void test6_intentional_hard_failure() {
    System.out.println("[test-execution] ENVIRONMENT = " + System.getenv("ENVIRONMENT"));
    System.out.println("[test-execution] Test6 attempt starting - this test always fails by design.");

    Assert.assertEquals("actual-value", "expected-value",
            "Intentional failure for Task 3 (retryOnFailure demonstration)");
}
```

A hard assertion on two constants — no network, no grid, no timing involved. That's the
point: a flaky test might pass on retry, which would leave the retry behaviour half-proven.
This one fails identically on every attempt, so the log shows one clean failure per attempt.

### The retry configuration

```yaml
retryOnFailure: true
maxRetries: 2
```

`maxRetries: 2` rather than the original `1` purely so the evidence is unambiguous — the
dashboard shows the initial attempt plus two retries rather than a single repeat.

Worth being precise about the semantics, since it's the sort of thing that comes up in the
follow-up round: this is HyperExecute retrying the failed **task** (the discovered `$test`
scenario, re-run on a VM), not TestNG's in-process `IRetryAnalyzer`. Both are legitimate
retry layers and they compose — the YAML one is what this task asks for, and it's the one
that also covers infrastructure-level failures rather than just assertion failures.

**Local verification** — the same run confirms the failure is real and deterministic
(`Test5` green, `Test6` red, every time):

```
[test-execution] Test6 attempt starting - this test always fails by design.
Total tests run: 2, Passes: 1, Failures: 1, Skips: 0
```

**Evidence:** _[dashboard screenshot showing the retry attempts — see "Still to do"]_

---

## Task 4 — Linux/Unix basics

Sample input: [`submission/task4/sample.log`](task4/sample.log) — a synthetic HyperExecute-style
job log. Full captured output: [`submission/task4/output.txt`](task4/output.txt).

```
2026-08-12T10:31:02Z Test_1 PASS staging chrome 12.4s
2026-08-12T10:31:19Z Test_2 PASS staging firefox 15.1s
2026-08-12T10:31:44Z Test_3 FAIL staging edge 9.7s AssertionError remaining-count mismatch
2026-08-12T10:32:01Z Test_4 PASS staging edge 11.2s
2026-08-12T10:32:10Z Test_5_Env PASS staging none 0.3s ENVIRONMENT=staging
2026-08-12T10:32:14Z Test_6_Retry FAIL staging none 0.2s AssertionError expected [expected-value] but found [actual-value]
2026-08-12T10:32:40Z Test_6_Retry FAIL staging none 0.2s ERROR retry attempt 1 of 2 failed
2026-08-12T10:33:05Z Test_6_Retry FAIL staging none 0.2s ERROR retry attempt 2 of 2 failed
2026-08-12T10:33:07Z JOB_SUMMARY INFO staging - 4 passed 2 failed
```

### 1. `grep` — find the failures

```bash
grep -E 'FAIL|ERROR' sample.log
```

Prints every line containing `FAIL` or `ERROR` (`-E` for the alternation).

```
2026-08-12T10:31:44Z Test_3 FAIL staging edge 9.7s AssertionError remaining-count mismatch
2026-08-12T10:32:14Z Test_6_Retry FAIL staging none 0.2s AssertionError expected [expected-value] but found [actual-value]
2026-08-12T10:32:40Z Test_6_Retry FAIL staging none 0.2s ERROR retry attempt 1 of 2 failed
2026-08-12T10:33:05Z Test_6_Retry FAIL staging none 0.2s ERROR retry attempt 2 of 2 failed
```

### 2. `awk` — extract the second column

```bash
awk '{print $2}' sample.log
```

Splits each line on whitespace and prints field 2 — the test name.

```
Test_1
Test_2
Test_3
Test_4
Test_5_Env
Test_6_Retry
Test_6_Retry
Test_6_Retry
JOB_SUMMARY
```

### 3. `sed` — find and replace

```bash
sed 's/staging/production/g' sample.log
```

Substitutes every occurrence of `staging` with `production` (`g` = all matches per line,
not just the first). Prints to stdout; `-i` would edit the file in place.

```
2026-08-12T10:31:02Z Test_1 PASS production chrome 12.4s
2026-08-12T10:31:19Z Test_2 PASS production firefox 15.1s
2026-08-12T10:31:44Z Test_3 FAIL production edge 9.7s AssertionError remaining-count mismatch
```

### 4. Chained — which tests failed, and how often

```bash
grep 'FAIL' sample.log | awk '{print $2}' | sort -u
```

Filters to failing lines, extracts the test name from each, and de-duplicates — the list
of distinct tests that failed.

```
Test_3
Test_6_Retry
```

```bash
grep -E 'FAIL|ERROR' sample.log | awk '{print $2}' | sort | uniq -c | sort -rn
```

Same filter and extraction, then counts occurrences per test and sorts by count descending —
the "which test is hurting most" view, and how you'd spot a retry loop in a real job log.

```
   3 Test_6_Retry
   1 Test_3
```

---

## Still to do (needs a LambdaTest account)

Everything above is written and locally verified — the YAML parses, discovery returns all
six tests, and the Task 4 output is real captured output. What remains needs credentials:

1. Sign up, grab Username + Access Key, install the HyperExecute CLI.
2. Push this repo to your own GitHub and run `./hyperexecute --config hyperexecute.yaml`.
3. Capture three screenshots and drop them into `submission/evidence/`:
   - Task 1: the job green on the dashboard
   - Task 2: `[pre-step] ENVIRONMENT = staging` and `[test-execution] ENVIRONMENT = staging`
   - Task 3: `Test_6_Retry` showing the initial attempt plus two retries
4. Replace the `_[evidence]_` placeholders above with those images or job links.

One thing to sanity-check on the first run: `concurrency: 4` should match your plan's
parallel-session limit.
