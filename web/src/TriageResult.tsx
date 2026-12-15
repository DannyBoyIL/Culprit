import type { Category, Failure, Group, Triage } from './api';

const CATEGORY: Record<Category, string> = {
  PRODUCT_BUG: 'Product bug',
  TEST_BUG: 'Test bug',
  ENVIRONMENT: 'Environment',
  FLAKY: 'Flaky test',
};

const count = (n: number, one: string, many: string) => `${n} ${n === 1 ? one : many}`;

export function TriageResult({ triage }: { triage: Triage }) {
  const byRules = triage.triagedBy === 'fingerprint' || triage.usedFallback;
  return (
    <section className="triage" aria-labelledby="result-title">
      <div>
        <h2 id="result-title" className="headline">
          {count(triage.failedTests, 'failed test', 'failed tests')},{' '}
          {count(triage.groups.length, 'cause', 'causes')}
        </h2>
        <p className="muted small">
          {byRules
            ? 'Triaged by fixed rules, without a model.'
            : `Triaged by ${triage.triagedBy.replace(/^single-/, '')}. Check the suspect before you fix it.`}
        </p>
      </div>
      {triage.commitMessage && (
        <details>
          <summary>Commit message</summary>
          <pre>{triage.commitMessage}</pre>
        </details>
      )}
      <ol className="groups">
        {triage.groups.map((group, index) => (
          <li key={index}>
            <GroupCard group={group} />
          </li>
        ))}
      </ol>
    </section>
  );
}

function GroupCard({ group }: { group: Group }) {
  return (
    <article className="card">
      <div className="group-head">
        <span className={`badge ${group.category.toLowerCase()}`}>{CATEGORY[group.category]}</span>
        <span className="muted small">{count(group.failures.length, 'test', 'tests')}</span>
      </div>
      <p className="explanation">{group.explanation}</p>
      {group.suspectFile && (
        <p className="suspect">
          <span className="muted small">Fix in</span> <code>{group.suspectFile}</code>
        </p>
      )}
      {group.suspectDiff && (
        <details>
          <summary>What the commit changed there</summary>
          <Diff text={group.suspectDiff} />
        </details>
      )}
      <details>
        <summary>Failed tests</summary>
        <ul className="failures">
          {group.failures.map((failure, index) => (
            <li key={index}>
              <FailureRow failure={failure} />
            </li>
          ))}
        </ul>
      </details>
    </article>
  );
}

function FailureRow({ failure }: { failure: Failure }) {
  const [testClass, method] = failure.test.split('#');
  return (
    <details>
      <summary>
        <code>
          {testClass.slice(testClass.lastIndexOf('.') + 1)}.{method}
        </code>
        {failure.flaky && <span className="muted small"> passed on rerun</span>}
      </summary>
      <pre>{failure.trace || `${failure.type}: ${failure.message}`}</pre>
    </details>
  );
}

function Diff({ text }: { text: string }) {
  return (
    <pre className="diff">
      {text.split('\n').map((line, index) => (
        <span key={index} className={line[0] === '+' ? 'added' : line[0] === '-' ? 'removed' : ''}>
          {line + '\n'}
        </span>
      ))}
    </pre>
  );
}
