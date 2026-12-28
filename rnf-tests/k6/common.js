import http from 'k6/http';
import { sleep } from 'k6';

// Each scenario declares its own expected answers, so the k6 failure rate counts only real errors
export function send(address, ballot, expected = [200]) {
  return http.post(`${address}/ballots`, ballot, {
    headers: { 'Content-Type': 'application/json' },
    timeout: '10s',
    responseCallback: http.expectedStatuses(...expected),
    tags: { name: 'POST /ballots' },
  });
}

/** Like a student who presses the button again: sends the same encrypted ballot until the receipt arrives. */
export function sendUntilReceipt(address, ballot, limitSeconds) {
  const start = Date.now();
  let failures = 0;
  while (true) {
    const answer = send(address, ballot);
    const seconds = (Date.now() - start) / 1000;
    if (answer.status === 200 || seconds > limitSeconds) {
      return { answer, failures, seconds };
    }
    failures++;
    sleep(1);
  }
}

export function report(file, rows) {
  const text = rows.map(([name, value]) => `${name}: ${value}`).join('\n') + '\n';
  return { stdout: '\n' + text, [`risultati/${file}`]: text };
}

export const count = (data, name) => (data.metrics[name] ? data.metrics[name].values.count : 0);
export const outcome = (ok) => (ok ? 'RAGGIUNTO' : 'NON RAGGIUNTO');
