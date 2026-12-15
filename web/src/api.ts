export type Category = 'PRODUCT_BUG' | 'TEST_BUG' | 'ENVIRONMENT' | 'FLAKY';

export interface Failure {
  test: string;
  flaky: boolean;
  type: string;
  message: string;
  trace: string;
}

export interface Group {
  category: Category;
  suspectFile: string | null;
  suspectDiff: string | null;
  explanation: string;
  failures: Failure[];
}

export interface Triage {
  id: string;
  createdAt: string | null;
  triagedBy: string;
  usedFallback: boolean;
  commitMessage: string;
  failedTests: number;
  groups: Group[];
}

export interface Demo {
  enabled: boolean;
  requestAccessUrl: string;
}

export interface Example {
  id: string;
  title: string;
  failedTests: number;
  causes: number;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response;
  try {
    response = await fetch(path, init);
  } catch {
    throw new Error('The server did not answer. Try again.');
  }
  if (!response.ok) {
    if (response.status === 404) throw new Error('This triage does not exist.');
    // Errors are RFC 9457 problem details; the detail is written for the user.
    const problem = (await response.json().catch(() => null)) as { detail?: string } | null;
    throw new Error(problem?.detail ?? 'Something went wrong. Try again.');
  }
  return (await response.json()) as T;
}

export const getDemo = () => request<Demo>('/api/demo');

export const getExamples = () => request<Example[]>('/api/examples');

export const getExample = (id: string) => request<Triage>(`/api/examples/${encodeURIComponent(id)}`);

export const getTriage = (id: string) => request<Triage>(`/api/triages/${encodeURIComponent(id)}`);

export function createTriage(reports: File[], diff: File | null, accessCode: string): Promise<Triage> {
  const form = new FormData();
  for (const report of reports) form.append('report', report);
  if (diff) form.append('diff', diff);
  return request<Triage>('/api/triages', {
    method: 'POST',
    body: form,
    headers: accessCode ? { 'X-Access-Code': accessCode } : {},
  });
}

const ACCESS_REQUEST_SUBJECT = 'Access code for the Culprit demo';
const ACCESS_REQUEST_BODY = `Hi Daniel,

I'd like to triage a build of my own in the Culprit demo.

Name:
Company or role:
`;

// A plain mailto link opens an empty email; this one opens it ready to send. Any other link, or one
// that already has a subject, is left as it is.
export function accessRequestHref(url: string): string {
  if (!url.startsWith('mailto:') || url.includes('?')) return url;
  return `${url}?subject=${encodeURIComponent(ACCESS_REQUEST_SUBJECT)}&body=${encodeURIComponent(ACCESS_REQUEST_BODY)}`;
}
