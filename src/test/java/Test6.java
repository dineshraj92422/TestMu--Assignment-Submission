import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Task 3 - a test that fails deterministically, so that `retryOnFailure: true` in the
 * HyperExecute YAML has something to retry.
 *
 * The failure is a hard assertion on two constants: it fails on the first attempt and on
 * every retry, with no dependency on the network, the grid, or timing. That matters for
 * this task - a flaky test could pass on retry and would leave the retry behaviour unproven,
 * whereas this one produces one identical failure per attempt in the logs.
 */
public class Test6 {

    @Test(description = "Task 3: deterministic hard assertion failure to demonstrate retryOnFailure")
    public void test6_intentional_hard_failure() {
        System.out.println("[test-execution] ENVIRONMENT = " + System.getenv("ENVIRONMENT"));
        System.out.println("[test-execution] Test6 attempt starting - this test always fails by design.");

        Assert.assertEquals("actual-value", "expected-value",
                "Intentional failure for Task 3 (retryOnFailure demonstration)");
    }
}
