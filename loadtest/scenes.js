// Author: Jiho Kim <rlawlgh0813@gmail.com>
// 목록 읽기와 풀이 등록 부하 시험. 장면을 하나씩 차례로 돌려 서로 영향을 주지 않게 한다.
import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const VUS = Number(__ENV.VUS || 20);
const DURATION_S = parseInt(__ENV.DURATION || '30s', 10);
const GAP_S = 5;
const PROBLEM_COUNT = 2000;

// SCENES 환경변수로 일부 장면만 돌릴 수 있다 (예: SCENES=public_latest,public_filtered)
const SCENES = (__ENV.SCENES || 'public_latest,public_filtered,problem_public,my_records,public_deep_page').split(',');

export const options = {
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
  scenarios: Object.fromEntries(SCENES.map((name, i) => [name, {
    executor: 'constant-vus',
    vus: VUS,
    duration: `${DURATION_S}s`,
    startTime: `${i * (DURATION_S + GAP_S)}s`,
    gracefulStop: '5s',
    exec: name,
  }])),
  // 장면별 수치를 요약에 남기려면 장면 태그가 붙은 threshold 가 있어야 한다 (항상 통과하는 조건)
  thresholds: Object.fromEntries(SCENES.flatMap((name) => [
    [`http_req_duration{scenario:${name}}`, ['max>=0']],
    [`http_reqs{scenario:${name}}`, ['count>=0']],
    [`http_req_failed{scenario:${name}}`, ['rate>=0']],
  ])),
};

export function setup() {
  const res = http.post(`${BASE_URL}/api/auth/login`,
    JSON.stringify({ email: 'loadtest@loadtest.example', password: 'password1234' }),
    { headers: { 'Content-Type': 'application/json' } });
  if (res.status !== 200) {
    throw new Error(`login failed: ${res.status}`);
  }
  return { token: res.json('accessToken') };
}

function get(name, path, headers) {
  const res = http.get(`${BASE_URL}${path}`, { headers, tags: { name } });
  check(res, { 'status 200': (r) => r.status === 200 });
}

const LATEST = 'page=0&size=20&sort=createdAt,desc';

// 공개 풀이 최신순 첫 쪽
export function public_latest() {
  get('public_latest', `/api/public/solution-records?${LATEST}`);
}

// 공개 풀이를 플랫폼 · 해결 상태로 거른 최신순 첫 쪽
export function public_filtered() {
  get('public_filtered', `/api/public/solution-records?platform=BOJ&solvingStatus=SOLVED&${LATEST}`);
}

// 문제 하나의 공개 풀이 (문제는 매번 무작위)
export function problem_public() {
  const problemId = 1 + Math.floor(Math.random() * PROBLEM_COUNT);
  get('problem_public', `/api/problems/${problemId}/public-solution-records?${LATEST}`);
}

// 풀이 5,000건을 가진 사용자의 내 풀이 목록
export function my_records(data) {
  get('my_records', `/api/me/solution-records?${LATEST}`, { Authorization: `Bearer ${data.token}` });
}

// 풀이 등록. 비공개로 넣어 공개 목록과 그 총 건수는 바뀌지 않는다. 제목으로 구분해 측정 뒤에 지운다.
function createRecord(name, problemCount, data) {
  const problemId = 1 + Math.floor(Math.random() * problemCount);
  const res = http.post(`${BASE_URL}/api/solution-records`,
    JSON.stringify({ problemId, title: 'loadtest-write', solvingStatus: 'SOLVED', reviewNeeded: false, visibility: 'PRIVATE' }),
    { headers: { Authorization: `Bearer ${data.token}`, 'Content-Type': 'application/json' }, tags: { name } });
  check(res, { 'status 201': (r) => r.status === 201 });
}

// 풀이 등록이 문제 5개에 몰릴 때
export function create_hot(data) {
  createRecord('create_hot', 5, data);
}

// 풀이 등록이 문제 2,000개에 고르게 퍼질 때
export function create_spread(data) {
  createRecord('create_spread', PROBLEM_COUNT, data);
}

// 공개 풀이의 깊은 쪽 (앞의 60,000건을 건너뛴다)
export function public_deep_page() {
  get('public_deep_page', '/api/public/solution-records?page=3000&size=20&sort=createdAt,desc');
}

export function handleSummary(data) {
  const round = (v) => Math.round(v * 10) / 10;
  const rows = SCENES.map((name) => {
    const duration = data.metrics[`http_req_duration{scenario:${name}}`].values;
    const requests = data.metrics[`http_reqs{scenario:${name}}`].values.count;
    return {
      scene: name,
      requests,
      rps: round(requests / DURATION_S),
      failed_rate: data.metrics[`http_req_failed{scenario:${name}}`].values.rate,
      med_ms: round(duration.med),
      p95_ms: round(duration['p(95)']),
      p99_ms: round(duration['p(99)']),
      max_ms: round(duration.max),
    };
  });
  const name = __ENV.RESULT_NAME || 'run';
  const result = { name, vus: VUS, duration_s: DURATION_S, rows };
  const table = rows
    .map((r) => `${r.scene.padEnd(18)} rps=${String(r.rps).padStart(7)} med=${String(r.med_ms).padStart(7)}ms p95=${String(r.p95_ms).padStart(7)}ms failed=${r.failed_rate}`)
    .join('\n');
  return {
    [`results/${name}.json`]: JSON.stringify(result, null, 2) + '\n',
    stdout: `${table}\n`,
  };
}
