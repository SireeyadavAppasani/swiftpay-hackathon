import http from 'k6/http';
import { check, sleep } from 'k6';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

// Configuration for constant 250 TPS arrival rate
export const options = {
  scenarios: {
    constant_request_rate: {
      executor: 'constant-arrival-rate',
      rate: 250, // 250 transactions per second
      timeUnit: '1s',
      duration: '2m', // Run for 2 minutes by default for verification (change as needed)
      preAllocatedVUs: 100,
      maxVUs: 500,
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'], // less than 1% failures
    http_req_duration: ['p(95)<200'], // 95% of requests should be below 200ms
  },
};

export default function () {
  const transactionId = uuidv4();
  const url = 'http://localhost:8080/v1/payments';
  
  const payload = JSON.stringify({
    transactionId: transactionId,
    senderId: 'user1',
    receiverId: 'user2',
    amount: 1.00,
    currency: 'USD',
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
    },
  };

  const res = http.post(url, payload, params);

  check(res, {
    'status is 201 Created': (r) => r.status === 201,
  });
}
