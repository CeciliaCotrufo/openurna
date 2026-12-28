// RNF3: no double vote, also when the two ballot boxes receive it at the same moment, and no forged token
import { SharedArray } from 'k6/data';
import http from 'k6/http';
import { Counter } from 'k6/metrics';
import { count, outcome, report, send } from './common.js';

const pairs = new SharedArray('pairs', () => JSON.parse(open('/work/doppio.json')));
const forged = new SharedArray('forged', () => JSON.parse(open('/work/falsi.json')));
const BOXES = ['http://ballot-box-1:8082', 'http://ballot-box-2:8082'];

const one = new Counter('exactly_one');
const both = new Counter('both_accepted');
const strange = new Counter('strange');
const reused = new Counter('reused_refused');
const repeated = new Counter('same_receipt');
const forgedRefused = new Counter('forged_refused');
const forgedAccepted = new Counter('forged_accepted');

export const options = { vus: 1, iterations: 1 };

export default function () {
  pairs.forEach((pair, i) => {
    // The same token with two different ballots, one for each ballot box, in parallel
    const params = { headers: { 'Content-Type': 'application/json' },
      responseCallback: http.expectedStatuses(200, 409) };
    const order = i % 2 === 0 ? BOXES : [...BOXES].reverse();
    const answers = http.batch(order.map((box, k) => ['POST', `${box}/ballots`, pair[k], params]));
    const accepted = answers.filter((answer) => answer.status === 200).length;
    const refused = answers.filter((answer) => answer.status === 409
      && answer.json('reason') === 'TOKEN_ALREADY_USED').length;
    if (accepted === 2) {
      both.add(1);
    } else if (accepted !== 1 || refused !== 1) {
      strange.add(1);
      console.warn(`pair ${i}: ${answers.map((answer) => answer.status)}`);
    } else {
      one.add(1);
      const winner = answers[0].status === 200 ? 0 : 1;
      console.log(answers[winner].json('ballotHash'));
      // Later, the other vote on the box that had accepted the first one
      const again = send(order[winner], pair[1 - winner], [409]);
      reused.add(again.status === 409 ? 1 : 0);
      // The accepted vote sent again to the other box is not a new vote: same receipt
      const retry = send(order[1 - winner], pair[winner]);
      repeated.add(retry.status === 200 && retry.json('ballotHash') === answers[winner].json('ballotHash') ? 1 : 0);
    }
  });
  forged.forEach((ballot, i) => {
    const answer = send(BOXES[i % 2], ballot, [403]);
    (answer.status === 200 ? forgedAccepted : forgedRefused).add(answer.status === 200 || answer.status === 403 ? 1 : 0);
  });
}

export function handleSummary(data) {
  const n = pairs.length;
  const ok = count(data, 'exactly_one') === n && count(data, 'reused_refused') === n
    && count(data, 'forged_refused') === forged.length;
  return report('doppio.txt', [
    ['Gettoni usati due volte nello stesso momento, uno per urna', n],
    ['Un voto accettato e uno rifiutato', count(data, 'exactly_one')],
    ['Due voti accettati (deve essere 0)', count(data, 'both_accepted')],
    ['Risposte inattese (deve essere 0)', count(data, 'strange')],
    ['Secondo tentativo più tardi, rifiutato', `${count(data, 'reused_refused')} su ${n}`],
    ['Stesso voto rimandato, stessa ricevuta', `${count(data, 'same_receipt')} su ${n}`],
    ['Gettoni falsi rifiutati', `${count(data, 'forged_refused')} su ${forged.length}`],
    ['Obiettivo RNF3 (100% rifiutati)', outcome(ok)],
  ]);
}
