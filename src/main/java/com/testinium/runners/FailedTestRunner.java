package com.testinium.runners;


import io.cucumber.junit.Cucumber;
import io.cucumber.junit.CucumberOptions;
import org.junit.runner.RunWith;

/**
 * Cucumber JUnit entry point that replays only the scenarios that failed in the previous run.
 * Its {@code features} option points at {@code @target/rerun.txt}, the rerun file that
 * {@code CukesRunner} writes through Cucumber's rerun plugin, and its {@code glue} option reuses
 * the {@code com/testinium/step_definitions} package that binds the full suite's steps. Maven
 * Surefire includes only {@code CukesRunner}, so this runner starts only when launched
 * deliberately.
 */
@RunWith(Cucumber.class)
@CucumberOptions(
        glue = "com/testinium/step_definitions",
        features = "@target/rerun.txt"
)
public class FailedTestRunner {

}
