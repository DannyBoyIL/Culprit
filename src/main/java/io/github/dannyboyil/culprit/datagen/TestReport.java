package io.github.dannyboyil.culprit.datagen;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/** Reads Surefire's JUnit XML: one outcome per test, and one merged report for the dataset. */
public final class TestReport {

  public enum Outcome {
    PASSED,
    FAILED,
    FLAKY,
    SKIPPED
  }

  /** What a test did, and how it failed: exception type and message with numbers masked. */
  public record Result(Outcome outcome, String symptom) {}

  private TestReport() {}

  /** A parser that refuses DOCTYPEs, so a report cannot pull in external entities. */
  public static DocumentBuilder secureParser() {
    try {
      DocumentBuilderFactory f = DocumentBuilderFactory.newInstance();
      f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      f.setXIncludeAware(false);
      f.setExpandEntityReferences(false);
      return f.newDocumentBuilder();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** Outcomes keyed by {@code class#method}, from a report with testsuite elements anywhere. */
  public static Map<String, Result> results(Document report) {
    Map<String, Result> results = new TreeMap<>();
    NodeList cases = report.getElementsByTagName("testcase");
    for (int i = 0; i < cases.getLength(); i++) {
      Element testcase = (Element) cases.item(i);
      String key = testcase.getAttribute("classname") + "#" + testcase.getAttribute("name");
      results.put(key, resultOf(testcase));
    }
    return results;
  }

  private static Result resultOf(Element testcase) {
    Element failure = firstChild(testcase, "failure", "error");
    if (failure != null) {
      return new Result(Outcome.FAILED, symptom(failure));
    }
    Element flake = firstChild(testcase, "flakyFailure", "flakyError");
    if (flake != null) {
      return new Result(Outcome.FLAKY, symptom(flake));
    }
    if (firstChild(testcase, "skipped") != null) {
      return new Result(Outcome.SKIPPED, null);
    }
    return new Result(Outcome.PASSED, null);
  }

  private static String symptom(Element failure) {
    String message = failure.getAttribute("message").replaceAll("\\d+", "#");
    return failure.getAttribute("type") + ": " + message;
  }

  private static Element firstChild(Element parent, String... names) {
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element e && List.of(names).contains(e.getTagName())) {
        return e;
      }
    }
    return null;
  }

  /**
   * Merges Surefire's TEST-*.xml files into one {@code <testsuites>} document, without the
   * properties block and host name that Surefire records about the machine.
   */
  public static Document merge(Path reportsDir) throws IOException {
    List<Path> files;
    try (Stream<Path> s = Files.list(reportsDir)) {
      files = s.filter(p -> p.getFileName().toString().matches("TEST-.*\\.xml")).sorted().toList();
    }
    DocumentBuilder parser = secureParser();
    Document merged = parser.newDocument();
    Element root = merged.createElement("testsuites");
    root.setAttribute("name", "shop");
    merged.appendChild(root);
    long tests = 0, failures = 0, errors = 0, skipped = 0;
    for (Path file : files) {
      Element suite;
      try {
        suite = parser.parse(file.toFile()).getDocumentElement();
      } catch (Exception e) {
        throw new IOException("Unreadable report " + file, e);
      }
      Element props = firstChild(suite, "properties");
      if (props != null) {
        suite.removeChild(props);
      }
      suite.removeAttribute("hostname");
      suite.removeAttributeNS(
          "http://www.w3.org/2001/XMLSchema-instance", "noNamespaceSchemaLocation");
      tests += Long.parseLong(suite.getAttribute("tests"));
      failures += Long.parseLong(suite.getAttribute("failures"));
      errors += Long.parseLong(suite.getAttribute("errors"));
      skipped += Long.parseLong(suite.getAttribute("skipped"));
      root.appendChild(merged.importNode(suite, true));
    }
    root.setAttribute("tests", String.valueOf(tests));
    root.setAttribute("failures", String.valueOf(failures));
    root.setAttribute("errors", String.valueOf(errors));
    root.setAttribute("skipped", String.valueOf(skipped));
    return merged;
  }

  public static String toXml(Document doc) {
    try {
      var t = TransformerFactory.newInstance().newTransformer();
      t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
      StringWriter out = new StringWriter();
      t.transform(new DOMSource(doc), new StreamResult(out));
      return out.toString();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public static Document parse(String xml) {
    try {
      return secureParser().parse(new org.xml.sax.InputSource(new java.io.StringReader(xml)));
    } catch (Exception e) {
      throw new IllegalArgumentException("Not a readable JUnit XML report", e);
    }
  }

  /** Tests that did not simply pass. */
  public static Map<String, Result> problems(Map<String, Result> results) {
    Map<String, Result> problems = new TreeMap<>();
    results.forEach((k, r) -> {
      if (r.outcome() == Outcome.FAILED || r.outcome() == Outcome.FLAKY) {
        problems.put(k, r);
      }
    });
    return problems;
  }

  static List<String> keys(Map<String, Result> m) {
    return new ArrayList<>(m.keySet());
  }
}
