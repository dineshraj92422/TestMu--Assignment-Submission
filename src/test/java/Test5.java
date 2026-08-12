import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Task 2 - read the environment variable that is declared in the HyperExecute YAML
 * (`env: ENVIRONMENT: staging`) from inside a test case and print it during execution.
 *
 * This test deliberately does NOT open a WebDriver session. The thing being proved is
 * that a YAML-declared variable reaches the test JVM on the HyperExecute VM, and a
 * browser session would only add grid latency and a second possible reason to fail.
 */
public class Test5 {

    @Test(description = "Task 2: print the ENVIRONMENT variable defined in hyperexecute.yaml")
    public void test5_print_environment_variable() {
        String environment = System.getenv("ENVIRONMENT");

        System.out.println("[test-execution] ENVIRONMENT = " + environment);

        Assert.assertNotNull(environment,
                "ENVIRONMENT was not visible to the test JVM. Check that the `env:` block in "
                        + "hyperexecute.yaml is a mapping and that the key name matches exactly.");
    }
}
