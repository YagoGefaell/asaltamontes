import { SharedArray } from 'k6/data';

/**
 * Accounts of the pool with their refresh token (data/tokens.json, made by prepare-tokens.js). The scenario reads the
 * file with open() (init context, relative to the scenario) and passes the text here: one copy shared by all the VUs.
 */
export function loadUsers(rawJson) {
  return new SharedArray('lt-users', () => {
    const users = JSON.parse(rawJson).users;
    if (!users || users.length === 0) {
      throw new Error('data/tokens.json has no users: run load/prepare-tokens.js');
    }
    return users;
  });
}
