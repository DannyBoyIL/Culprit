import { type FormEvent, useEffect, useRef, useState } from 'react';
import {
  type Demo,
  type Example,
  type Triage,
  accessRequestHref,
  createTriage,
  getDemo,
  getExample,
  getExamples,
  getTriage,
} from './api';
import { TriageResult } from './TriageResult';

const CODE_KEY = 'culprit-access-code';

/** The address names what is shown, so a result can be shared: ?example=… or ?triage=… */
function fromAddress(): (() => Promise<Triage>) | null {
  const query = new URLSearchParams(location.search);
  const example = query.get('example');
  const triage = query.get('triage');
  if (example) return () => getExample(example);
  if (triage) return () => getTriage(triage);
  return null;
}

export function App() {
  const [examples, setExamples] = useState<Example[]>([]);
  const [demo, setDemo] = useState<Demo | null>(null);
  const [accessCode, setAccessCode] = useState(() => localStorage.getItem(CODE_KEY) ?? '');
  const [reports, setReports] = useState<File[]>([]);
  const [diff, setDiff] = useState<File | null>(null);
  const [triage, setTriage] = useState<Triage | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  // Only the latest request may show its answer.
  const latest = useRef(0);
  const result = useRef<HTMLDivElement>(null);

  async function show(load: () => Promise<Triage>, address?: (triage: Triage) => string) {
    const mine = ++latest.current;
    setLoading(true);
    setError(null);
    setTriage(null);
    try {
      const loaded = await load();
      if (mine !== latest.current) return;
      setTriage(loaded);
      if (address) {
        history.pushState(null, '', address(loaded));
        // The result is below the form, so bring it into view for whoever asked for it.
        requestAnimationFrame(() => result.current?.scrollIntoView());
      }
    } catch (caught) {
      if (mine !== latest.current) return;
      setError(caught instanceof Error ? caught.message : 'Something went wrong. Try again.');
    } finally {
      if (mine === latest.current) setLoading(false);
    }
  }

  useEffect(() => {
    getExamples().then(setExamples, () => setExamples([]));
    getDemo().then(setDemo, () => setDemo(null));
    function followAddress() {
      const load = fromAddress();
      if (load) {
        void show(load);
      } else {
        latest.current++;
        setTriage(null);
        setError(null);
        setLoading(false);
      }
    }
    followAddress();
    window.addEventListener('popstate', followAddress);
    return () => window.removeEventListener('popstate', followAddress);
  }, []);

  function onSubmit(event: FormEvent) {
    event.preventDefault();
    if (reports.length === 0 || loading) return;
    void show(
      () => createTriage(reports, diff, accessCode.trim()),
      (created) => `?triage=${created.id}`,
    );
  }

  return (
    <main>
      <header>
        <h1>Culprit</h1>
        <p className="muted">
          Your build broke. Culprit groups the failed tests by cause, says whether the product, a test or the
          environment is at fault, and points at the file to fix.
        </p>
      </header>

      {examples.length > 0 && (
        <section className="card" aria-labelledby="examples-title">
          <h2 id="examples-title">Try a broken build</h2>
          <ul className="examples">
            {examples.map((example) => (
              <li key={example.id}>
                <button
                  type="button"
                  className="example"
                  aria-pressed={triage?.id === example.id}
                  onClick={() =>
                    void show(
                      () => getExample(example.id),
                      () => `?example=${example.id}`,
                    )
                  }
                >
                  {example.title}
                  <span className="muted small">
                    {example.failedTests} failed tests, {example.causes} causes
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}

      <form onSubmit={onSubmit} className="card">
        <h2>Triage your own build</h2>
        <div className="field">
          <label htmlFor="report">JUnit XML report</label>
          <input
            id="report"
            type="file"
            accept=".xml"
            multiple
            onChange={(event) => setReports([...(event.target.files ?? [])])}
          />
          <span className="muted small">
            All the files from <code>target/surefire-reports</code>, up to 5 MB.
          </span>
        </div>
        <div className="field">
          <label htmlFor="diff">Diff of the commit (optional)</label>
          <input
            id="diff"
            type="file"
            accept=".patch,.diff,.txt"
            onChange={(event) => setDiff(event.target.files?.[0] ?? null)}
          />
          <span className="muted small">
            From <code>git show HEAD &gt; commit.patch</code>. Without it there is no change to blame.
          </span>
        </div>
        {demo?.enabled && (
          <div className="field">
            <label htmlFor="access-code">Access code</label>
            <input
              id="access-code"
              type="password"
              autoComplete="off"
              required
              pattern="[ -~]+"
              title="Letters, digits and punctuation"
              value={accessCode}
              onChange={(event) => {
                setAccessCode(event.target.value);
                localStorage.setItem(CODE_KEY, event.target.value);
              }}
            />
            <span className="muted small">
              Your own builds go to Gemini live and need a personal code.{' '}
              {demo.requestAccessUrl && <a href={accessRequestHref(demo.requestAccessUrl)}>Request one</a>}
            </span>
            <span className="muted small">
              The triage is stored on this server, and anyone with its link can read it. Leave out private
              code.
            </span>
          </div>
        )}
        <button type="submit" disabled={loading || reports.length === 0}>
          {loading ? 'Triaging…' : 'Triage'}
        </button>
      </form>

      <div ref={result} aria-live="polite" className="result">
        {loading && <p className="muted">Reading the failures…</p>}
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {triage && <TriageResult key={triage.id} triage={triage} />}
      </div>
    </main>
  );
}
