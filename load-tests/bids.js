// Many people bid at the same time, as fast as they can.
// Settings: AUCTIONS (1 = everyone wants the same item), PEOPLE, DURATION.
import http from 'k6/http';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const AUCTIONS = Number(__ENV.AUCTIONS || 1);
const PEOPLE = Number(__ENV.PEOPLE || 50);
const DURATION = __ENV.DURATION || '20s';

const accepted = new Counter('bids_accepted');
const outbid = new Counter('bids_outbid');
const failed = new Counter('bids_failed');
const bidTime = new Trend('bid_time', true);

export const options = {
  scenarios: {
    bidding: { executor: 'constant-vus', vus: PEOPLE, duration: DURATION },
  },
  setupTimeout: '3m',
  summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max'],
  // Any answer other than "accepted" or "someone was faster" fails the test.
  thresholds: { bids_failed: ['count==0'] },
};

export function setup() {
  const run = Date.now();
  const endTime = new Date(run + 60 * 60 * 1000).toISOString();

  const sellerToken = createUser(`seller-${run}`);
  const tokens = [];
  for (let i = 0; i < PEOPLE; i++) {
    const token = createUser(`bidder-${run}-${i}`);
    expectStatus(post('/api/wallet/deposits', { amountCents: 100000000 }, token, `deposit-${run}-${i}`), 200);
    tokens.push(token);
  }

  const auctionIds = [];
  for (let i = 0; i < AUCTIONS; i++) {
    const auction = { title: `Auction ${i}`, startingPriceCents: 1, endTime };
    auctionIds.push(expectStatus(post('/api/auctions', auction, sellerToken), 201).json('id'));
  }
  return { run, tokens, auctionIds };
}

export default function (data) {
  const bidNumber = exec.scenario.iterationInTest + 1;
  const token = data.tokens[exec.vu.idInTest % data.tokens.length];
  const auctionId = data.auctionIds[Math.floor(Math.random() * data.auctionIds.length)];

  // Every bid is higher than the ones before it, so most of them are accepted.
  const response = post(`/api/auctions/${auctionId}/bids`, { amountCents: bidNumber }, token,
    `bid-${data.run}-${bidNumber}`);

  bidTime.add(response.timings.duration);
  if (response.status === 200) {
    accepted.add(1);
  } else if (response.status === 409 && response.body.includes('must be higher')) {
    outbid.add(1);
  } else {
    failed.add(1);
    console.error(`Unexpected answer ${response.status}: ${response.body}`);
  }
}

export function handleSummary(data) {
  const count = (name) => (data.metrics[name] ? data.metrics[name].values.count : 0);
  const seconds = parseFloat(DURATION);
  const time = data.metrics.bid_time.values;
  const ms = (value) => `${value.toFixed(0)} ms`;
  const text = `
  ${PEOPLE} people, ${AUCTIONS} auction(s), ${DURATION}
  Bids per second:   ${((count('bids_accepted') + count('bids_outbid')) / seconds).toFixed(0)}
  Accepted:          ${count('bids_accepted')}
  Outbid meanwhile:  ${count('bids_outbid')}
  Failed:            ${count('bids_failed')}
  Response time:     half under ${ms(time.med)}, 95% under ${ms(time['p(95)'])}, 99% under ${ms(time['p(99)'])}
`;
  return { stdout: text };
}

function createUser(name) {
  const user = { name, email: `${name}@example.com`, password: 'load test password' };
  expectStatus(post('/api/register', user), 201);
  return expectStatus(post('/api/login', user), 200).json('token');
}

function post(path, body, token, idempotencyKey) {
  const headers = { 'Content-Type': 'application/json' };
  if (token) headers.Authorization = `Bearer ${token}`;
  if (idempotencyKey) headers['Idempotency-Key'] = idempotencyKey;
  return http.post(BASE_URL + path, JSON.stringify(body), { headers });
}

function expectStatus(response, status) {
  if (response.status !== status) {
    throw new Error(`Expected ${status}, got ${response.status}: ${response.body}`);
  }
  return response;
}
