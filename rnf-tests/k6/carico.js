// RNF6: 500 votes in 10 minutes, 95% of the receipts within 2 seconds
import { SharedArray } from 'k6/data';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';
import { count, outcome, report, send } from './common.js';

const votes = new SharedArray('votes', () => JSON.parse(open('/work/carico.json')));
const minutes = Number(__ENV.MINUTI || 10);
const receipts = new Counter('receipts');
const refused = new Counter('refused');
const receiptTime = new Trend('receipt_time', true);

export const options = {
  scenarios: {
    load: {
      executor: 'constant-arrival-rate',
      rate: votes.length, timeUnit: `${minutes * 60}s`, duration: `${minutes * 60}s`,
      preAllocatedVUs: 50, maxVUs: 200,
    },
  },
  summaryTrendStats: ['min', 'med', 'avg', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const index = exec.scenario.iterationInTest;
  if (index >= votes.length) {
    return;
  }
  const answer = send('http://haproxy:8082', votes[index]);
  // Also a refused or lost request counts in the time, otherwise the errors would look fast
  receiptTime.add(answer.timings.duration);
  if (answer.status === 200) {
    receipts.add(1);
    console.log(answer.json('ballotHash'));
  } else {
    refused.add(1);
  }
}

export function handleSummary(data) {
  const time = data.metrics.receipt_time.values;
  const ms = (value) => `${Math.round(value)} ms`;
  const got = count(data, 'receipts');
  return report('carico.txt', [
    ['Voti da inviare', `${votes.length} in ${minutes} minuti`],
    ['Ricevute ottenute', got],
    ['Voti senza ricevuta', votes.length - got],
    ['Tempo mediano', ms(time.med)],
    ['95° percentile', ms(time['p(95)'])],
    ['99° percentile', ms(time['p(99)'])],
    ['Tempo massimo', ms(time.max)],
    ['Obiettivo RNF6 (95% entro 2000 ms)', outcome(got === votes.length && time['p(95)'] <= 2000)],
  ]);
}
