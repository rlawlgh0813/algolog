// Author: Jiho Kim <rlawlgh0813@gmail.com>
// 장애 실험. 평소 요청이 일정하게 들어오는 중에, 공개 목록의 깊은 쪽을 계속 넘기는 요청(크롤러)이 잠깐 끼어든다.
// 평소 요청은 응답이 늦어져도 같은 빠르기로 계속 들어온다 (실제 사용자는 서버가 느리다고 덜 오지 않는다).
import http from 'k6/http';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const RATE = Number(__ENV.RATE || 40);
const TOTAL_S = Number(__ENV.TOTAL_S || 240);
const CRAWL_START_S = Number(__ENV.CRAWL_START_S || 60);
const CRAWL_S = Number(__ENV.CRAWL_S || 60);
const CRAWLERS = Number(__ENV.CRAWLERS || 20);
const PROBLEM_COUNT = 2000;
const LATEST = 'page=0&size=20&sort=createdAt,desc';
// 사용자가 기다리다 포기하는 시간
const GIVE_UP = '10s';

export const options = {
  scenarios: {
    normal: {
      executor: 'constant-arrival-rate',
      rate: RATE,
      timeUnit: '1s',
      duration: `${TOTAL_S}s`,
      preAllocatedVUs: 50,
      // 모든 요청이 포기 시간까지 걸려도 요청 수를 유지할 만큼
      maxVUs: RATE * 12,
      exec: 'normal',
    },
    crawler: {
      executor: 'constant-vus',
      vus: CRAWLERS,
      startTime: `${CRAWL_START_S}s`,
      duration: `${CRAWL_S}s`,
      gracefulStop: '0s',
      exec: 'crawler',
    },
  },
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

// 평소 요청: 공개 목록 40%, 문제별 목록 30%, 내 목록 20%, 풀이 등록 10%
export function normal(data) {
  const auth = { Authorization: `Bearer ${data.token}` };
  const pick = Math.random();
  const problemId = 1 + Math.floor(Math.random() * PROBLEM_COUNT);
  if (pick < 0.4) {
    http.get(`${BASE_URL}/api/public/solution-records?${LATEST}`, { tags: { name: 'public_latest' }, timeout: GIVE_UP });
  } else if (pick < 0.7) {
    http.get(`${BASE_URL}/api/problems/${problemId}/public-solution-records?${LATEST}`,
      { tags: { name: 'problem_public' }, timeout: GIVE_UP });
  } else if (pick < 0.9) {
    http.get(`${BASE_URL}/api/me/solution-records?${LATEST}`, { headers: auth, tags: { name: 'my_records' }, timeout: GIVE_UP });
  } else {
    http.post(`${BASE_URL}/api/solution-records`,
      JSON.stringify({ problemId, title: 'loadtest-write', solvingStatus: 'SOLVED', reviewNeeded: false, visibility: 'PRIVATE' }),
      { headers: { ...auth, 'Content-Type': 'application/json' }, tags: { name: 'create' }, timeout: GIVE_UP });
  }
}

// 크롤러: 공개 목록을 3,000번째 쪽부터 한 쪽씩 넘긴다 (공개 풀이 7만 건은 3,510쪽이다)
export function crawler() {
  const page = 3000 + ((__VU * 37 + __ITER) % 500);
  http.get(`${BASE_URL}/api/public/solution-records?page=${page}&size=20&sort=createdAt,desc`,
    { tags: { name: 'crawler' }, timeout: '120s' });
}
