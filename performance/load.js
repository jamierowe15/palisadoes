// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
// Steady arrivals, not a fixed number of users: real customers do not slow down because the bank is slow.
import http from 'k6/http';
import { check } from 'k6';

// The whole platform shares one machine with this test, so the load follows the machine: 2 payments a second for
// each processor. The limit never moves. A smaller machine gets less traffic, not an easier target.
const rate = 2 * Number(__ENV.CPUS || 2);
const steady = { executor: 'constant-arrival-rate', rate, timeUnit: '1s', preAllocatedVUs: 50 };

export const options = {
  scenarios: {
    // Java compiles its busiest code while it runs, so the first seconds say little about the hours after them.
    warmup: { ...steady, duration: '20s' },
    payments: { ...steady, duration: '40s', startTime: '20s' },
  },
  thresholds: {
    'http_req_duration{scenario:payments}': ['p(95)<750'],
    checks: ['rate>0.99'],
    dropped_iterations: ['count<10'],
  },
};

const base = 'http://localhost';
const headers = { Authorization: `Bearer ${__ENV.TOKEN}`, 'Content-Type': 'application/json' };
const wallet = '0x' + '7'.repeat(40);
const account = `LOAD-${__ENV.RUN}`;

export function setup() {
  http.put(`${base}:8081/accounts/${account}`, JSON.stringify({ owner: 'Load Test', wallet, deposit: 100000000 }), { headers });
}

export default function () {
  const reply = http.post(`${base}:8082/payments`,
    JSON.stringify({ account, customer: 'Load Test', wallet, amount: 100 }),
    { headers: { ...headers, 'Idempotency-Key': `${__ENV.RUN}-${__VU}-${__ITER}` } });
  check(reply, { accepted: (r) => r.status === 202 });
}
