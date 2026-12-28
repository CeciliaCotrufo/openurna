// RNF5: one ballot box is killed while the students are voting
import { SharedArray } from 'k6/data';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';
import { count, outcome, report, sendUntilReceipt } from './common.js';

const votes = new SharedArray('votes', () => JSON.parse(open('/work/guasto.json')));
const receipts = new Counter('receipts');
const failures = new Counter('failures');
const students = new Counter('students_with_failures');
const wait = new Trend('wait');

export const options = {
  scenarios: {
    voting: {
      executor: 'constant-arrival-rate', rate: 2, timeUnit: '1s', duration: `${votes.length / 2}s`,
      preAllocatedVUs: 60, maxVUs: 120, gracefulStop: '60s',
    },
  },
};

export default function () {
  const index = exec.scenario.iterationInTest;
  if (index >= votes.length) {
    return;
  }
  const result = sendUntilReceipt('http://haproxy:8082', votes[index], 60);
  wait.add(result.seconds);
  failures.add(result.failures);
  students.add(result.failures > 0 ? 1 : 0);
  if (result.answer.status === 200) {
    receipts.add(1);
    console.log(result.answer.json('ballotHash'));
  }
}

export function handleSummary(data) {
  const longest = data.metrics.wait.values.max;
  const got = count(data, 'receipts');
  return report('guasto.txt', [
    ['Voti inviati durante la prova', votes.length],
    ['Ricevute ottenute', got],
    ['Studenti che hanno dovuto riprovare', count(data, 'students_with_failures')],
    ['Tentativi falliti in tutto', count(data, 'failures')],
    ['Attesa più lunga per una ricevuta', `${longest.toFixed(1)} s`],
    ['Obiettivo RNF5 (ripresa entro 30 s)', outcome(got === votes.length && longest <= 30)],
  ]);
}
