package io.github.dannyboyil.culprit.report;

/** One {@code at ...} line of a stack trace. */
public record Frame(String className, String method, String file, int line) {

  /** The class without any {@code $Inner} part. */
  public String outerClass() {
    int dollar = className.indexOf('$');
    return dollar < 0 ? className : className.substring(0, dollar);
  }

  /** Where the source file sits under a source root, e.g. {@code shop/PricingService.java}. */
  public String sourcePath() {
    String outer = outerClass();
    int dot = outer.lastIndexOf('.');
    String dir = dot < 0 ? "" : outer.substring(0, dot).replace('.', '/') + "/";
    return dir + file;
  }
}
