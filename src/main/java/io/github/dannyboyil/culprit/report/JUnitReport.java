package io.github.dannyboyil.culprit.report;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

/** Reads the failures out of a JUnit XML report, as Maven Surefire writes it. */
public final class JUnitReport {

  /** Reports above this size are refused. */
  public static final int MAX_BYTES = 5 * 1024 * 1024;

  private static final Pattern FRAME =
      Pattern.compile("^\\s*at (?:\\S+/)?([\\w$.]+)\\.([\\w$<>]+)\\(([^:)]*)(?::(\\d+))?\\)");
  private static final Pattern CAUSE = Pattern.compile("^Caused by: ([\\w$.]+)");

  private JUnitReport() {}

  /** A parser that refuses DOCTYPEs, so a report cannot pull in external entities (XXE). */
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

  /** The failed and flaky tests of a report, in report order. */
  public static List<TestFailure> failures(String xml) {
    if (xml.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
      throw new IllegalArgumentException("Report is larger than " + MAX_BYTES + " bytes");
    }
    Document doc;
    try {
      doc = secureParser().parse(new InputSource(new StringReader(xml)));
    } catch (Exception e) {
      throw new IllegalArgumentException("Not a readable JUnit XML report", e);
    }
    List<TestFailure> failures = new ArrayList<>();
    NodeList cases = doc.getElementsByTagName("testcase");
    for (int i = 0; i < cases.getLength(); i++) {
      Element testcase = (Element) cases.item(i);
      Element failed = child(testcase, "failure", "error");
      Element flake = failed == null ? child(testcase, "flakyFailure", "flakyError") : null;
      Element problem = failed != null ? failed : flake;
      if (problem == null) {
        continue;
      }
      String trace = failed != null ? failed.getTextContent() : text(child(flake, "stackTrace"));
      String testClass = testcase.getAttribute("classname");
      failures.add(
          new TestFailure(
              testClass + "#" + testcase.getAttribute("name"),
              testClass,
              flake != null,
              problem.getAttribute("type"),
              problem.getAttribute("message").strip(),
              causes(trace),
              frames(trace),
              trace));
    }
    return failures;
  }

  static List<Frame> frames(String trace) {
    List<Frame> frames = new ArrayList<>();
    for (String line : trace.lines().toList()) {
      Matcher m = FRAME.matcher(line);
      if (m.find()) {
        int lineNo = m.group(4) == null ? -1 : Integer.parseInt(m.group(4));
        frames.add(new Frame(m.group(1), m.group(2), m.group(3), lineNo));
      }
    }
    return frames;
  }

  static List<String> causes(String trace) {
    List<String> causes = new ArrayList<>();
    for (String line : trace.lines().toList()) {
      Matcher m = CAUSE.matcher(line.strip());
      if (m.find()) {
        causes.add(m.group(1));
      }
    }
    return causes;
  }

  private static String text(Element e) {
    return e == null ? "" : e.getTextContent();
  }

  private static Element child(Element parent, String... names) {
    for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
      if (n instanceof Element e && List.of(names).contains(e.getTagName())) {
        return e;
      }
    }
    return null;
  }
}
