package io.github.dannyboyil.culprit.triage;

/** Where the fix for a failure group belongs. */
public enum Category {
  /** The code under test is wrong. */
  PRODUCT_BUG,
  /** The test is wrong, or did not follow an intended change. */
  TEST_BUG,
  /** The machine, network or a service the tests need is broken. */
  ENVIRONMENT,
  /** The test failed and then passed on a rerun. */
  FLAKY
}
