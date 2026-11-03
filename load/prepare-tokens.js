// STEP 1 (once, about 25 minutes for 100 accounts): logs in the pool accounts SLOWLY and saves their refresh tokens
// in load/data/tokens.json (git-ignored; the tokens are credentials for 7 days).
//
// Why so slow: /auth/login allows 5 per minute per IP and the laptop is a single IP. One login every 15 s (4 per
// minute) stays below it and leaves room for the hand tests. It is resumable: if the file exists, the accounts that
// already have a token are skipped.
//
//   k6 run -e LT_PASSWORD='...' load/prepare-tokens.js            (run it from the root of the repo)
//   Options: -e TOKENS=100 (accounts)  -e LOGIN_EVERY_S=15  -e BASE_URL=...  -e TOKENS_OUT=load/data/tokens.json
import { sleep } from 'k6';
import exec from 'k6/execution';

import { BASE_URL, PASSWORD, requirePassword } from './lib/config.js';
import { login, userName } from './lib/api.js';

const COUNT = Number(__ENV.TOKENS || 100);
const EVERY_S = Number(__ENV.LOGIN_EVERY_S || 15);
const OUT = __ENV.TOKENS_OUT || 'load/data/tokens.json';

export const options = {
  scenarios: {
    prepare: { executor: 'shared-iterations', vus: 1, iterations: 1, maxDuration: '4h' },
  },
};

let previous = [];
try {
  const file = JSON.parse(open('./data/tokens.json'));
  // Tokens of another server are of no use
  previous = file.baseUrl === BASE_URL ? file.users || [] : [];
} catch (e) {
  // first time: there is no file yet
}
const collected = previous.slice();

export function setup() {
  requirePassword();
}

export default function () {
  for (let n = collected.length + 1; n <= COUNT; n++) {
    const username = userName(n);
    const session = login(username, PASSWORD);
    if (!session) {
      exec.test.abort(`Login of ${username} failed: wrong LT_PASSWORD, seed not loaded or rate limit. ${collected.length} tokens are saved.`);
    }
    collected.push({ username, refreshToken: session.refreshToken });
    console.log(`${collected.length}/${COUNT} ${username}`);
    if (n < COUNT) {
      sleep(EVERY_S);
    }
  }
}

export function handleSummary() {
  const file = { baseUrl: BASE_URL, createdAt: new Date().toISOString(), users: collected };
  return {
    [OUT]: JSON.stringify(file, null, 1),
    stdout: `\n${collected.length} tokens saved in ${OUT}\n`,
  };
}
