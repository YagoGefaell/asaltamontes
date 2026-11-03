// Minimal STOMP 1.2 over a raw WebSocket (the backend exposes /ws-asaltamontes without SockJS).

export function frame(command, headers, body) {
  const lines = [command];
  Object.keys(headers).forEach((name) => lines.push(`${name}:${headers[name]}`));
  return lines.join('\n') + '\n\n' + (body || '') + '\0';
}

/** { command, headers, body } of a received frame, or null for a heartbeat (a bare newline). */
export function parse(data) {
  const text = String(data).replace(/\0+$/, '');
  if (text.trim() === '') {
    return null;
  }
  const separator = text.indexOf('\n\n');
  const head = (separator === -1 ? text : text.slice(0, separator)).split('\n');
  const headers = {};
  head.slice(1).forEach((line) => {
    const colon = line.indexOf(':');
    const name = line.slice(0, colon);
    // STOMP: if a header repeats, the first one counts
    if (colon > 0 && headers[name] === undefined) {
      headers[name] = line.slice(colon + 1);
    }
  });
  return { command: head[0], headers, body: separator === -1 ? '' : text.slice(separator + 2) };
}
