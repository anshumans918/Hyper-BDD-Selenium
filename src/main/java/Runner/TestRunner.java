package Runner;

import io.cucumber.testng.CucumberOptions;
import io.cucumber.testng.FeatureWrapper;
import io.cucumber.testng.PickleWrapper;
import io.cucumber.testng.TestNGCucumberRunner;
import org.openqa.selenium.MutableCapabilities;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.edge.EdgeOptions;
import org.openqa.selenium.firefox.FirefoxOptions;
import org.openqa.selenium.remote.RemoteWebDriver;
import org.openqa.selenium.safari.SafariOptions;
import org.testng.annotations.*;

import java.net.URL;
import java.util.HashMap;

@CucumberOptions(
        features = "src/main/java/Features",
        glue = {"Steps"},
        tags = "not @Ignore",
        plugin = {
                "pretty",
                "html:target/cucumber-reports/cucumber-pretty.html",
                "rerun:target/cucumber-reports/rerun.txt"
        })

public class TestRunner {
    private TestNGCucumberRunner testNGCucumberRunner;

    public static RemoteWebDriver connection;

    // Each <test> in xml/cucumber_*.xml (one per browser) gets its own JSON report, named after the
    // tag filter and browser, so runs for other browsers or tags in the same task don't overwrite it:
    // target/cucumber-reports/CucumberTestReport__<tag>__<browser>__<version>__<platform>.json
    @BeforeClass(alwaysRun = true)
    @Parameters({"browser", "version", "platform"})
    public void setUpCucumber(String browser, String version, String platform) {
        String tags = System.getProperty("cucumber.filter.tags");
        String jsonPlugin = "json:target/cucumber-reports/CucumberTestReport__"
                + String.join("__", slug(tags == null ? "all" : tags), slug(browser), slug(version), slug(platform))
                + ".json";
        testNGCucumberRunner = new TestNGCucumberRunner(this.getClass(), key -> {
            String value = System.getProperty(key);
            if (!"cucumber.plugin".equals(key)) return value;
            return value == null || value.isBlank() ? jsonPlugin : value + "," + jsonPlugin;
        });
    }

    private static String slug(String s) {
        return s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    @BeforeMethod(alwaysRun = true)
    @Parameters({"browser", "version", "platform"})
    public void setUpClass(String browser, String version, String platform) throws Exception {
        String username = System.getenv("LT_USERNAME") == null ? "LT_USERNAME" : System.getenv("LT_USERNAME");
        String accesskey = System.getenv("LT_ACCESS_KEY") == null ? "LT_ACCESS_KEY" : System.getenv("LT_ACCESS_KEY");

        MutableCapabilities browserOptions;
        if (browser.equalsIgnoreCase("chrome")) {
            browserOptions = new ChromeOptions();
        } else if (browser.equalsIgnoreCase("firefox")) {
            browserOptions = new FirefoxOptions();
        } else if (browser.equalsIgnoreCase("Microsoft Edge")) {
            browserOptions = new EdgeOptions();
        } else if (browser.equalsIgnoreCase("safari")) {
            browserOptions = new SafariOptions();
        } else {
            browserOptions = new ChromeOptions();
        }

        browserOptions.setCapability("platformName", platform);
        browserOptions.setCapability("browserVersion", version);

        HashMap<String, Object> ltOptions = new HashMap<String, Object>();
        ltOptions.put("build", "Demo: Cucumber TestNG on HyperTest Grid");
        ltOptions.put("network", true);
        ltOptions.put("video", true);
        ltOptions.put("console", true);
        ltOptions.put("visual", true);
        ltOptions.put("w3c", true);
        ltOptions.put("plugin", "java-testNG");

        browserOptions.setCapability("LT:Options", ltOptions);

        String gridURL = "https://" + username + ":" + accesskey + "@hub.lambdatest.com/wd/hub";
        connection = new RemoteWebDriver(new URL(gridURL), browserOptions);
        System.out.println(connection.getSessionId());
    }

    @Test(groups = "cucumber", description = "Runs Cucumber Feature", dataProvider = "scenarios")
    public void scenario(PickleWrapper pickle, FeatureWrapper cucumberFeature) {
        testNGCucumberRunner.runScenario(pickle.getPickle());
    }

    @DataProvider
    public Object[][] scenarios() {
        return testNGCucumberRunner.provideScenarios();
    }

    @AfterClass(alwaysRun = true)
    public void tearDownClass() throws Exception {
        testNGCucumberRunner.finish();
    }
}
