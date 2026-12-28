// Fails until both ballot boxes answer
import http from 'k6/http';

export const options = { thresholds: { http_req_failed: ['rate==0'] } };

export default function () {
  ['ballot-box-1', 'ballot-box-2', 'haproxy'].forEach((box) => http.get(`http://${box}:8082/actuator/health`));
}
