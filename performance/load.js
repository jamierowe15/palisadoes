// Steady arrivals, not a fixed number of users: real customers do not slow down because the bank is slow.
import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: { payments: { executor: 'constant-arrival-rate', rate: 10, timeUnit: '1s', duration: '30s', preAllocatedVUs: 50 } },
  thresholds: { http_req_duration: ['p(95)<750'], checks: ['rate>0.99'], dropped_iterations: ['count<10'] },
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
