package io.github.yagogefaell.asaltamontes.support;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestComponent;

import io.github.yagogefaell.asaltamontes.push.domain.PushChannel;
import io.github.yagogefaell.asaltamontes.push.service.PushMessage;
import io.github.yagogefaell.asaltamontes.push.service.PushSender;
import io.github.yagogefaell.asaltamontes.push.service.PushTarget;

/**
 * Fake {@link PushSender} of the WEB_PUSH channel for integration tests (T42b): keeps what would have been sent, by
 * endpoint, and answers {@code DELIVERED} unless the test says otherwise. The real WebPushSender stays off in tests
 * (no VAPID keys), so the dispatcher uses this one. Tokens are unique per test, so tests do not see each other's pushes.
 */
@TestComponent
public class RecordingPushSender implements PushSender {

    public record Sent(String token, PushMessage message) {
    }

    private final List<Sent> sent = new CopyOnWriteArrayList<>();
    private final Map<String, Result> answers = new ConcurrentHashMap<>();
    private final Map<String, Outcome> outcomes = new ConcurrentHashMap<>();

    @Override
    public PushChannel channel() {
        return PushChannel.WEB_PUSH;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public Result send(PushTarget target, PushMessage message) {
        sent.add(new Sent(target.token(), message));
        return answers.getOrDefault(target.token(), Result.DELIVERED);
    }

    @Override
    public Outcome deliver(PushTarget target, PushMessage message) {
        Outcome detailed = outcomes.get(target.token());
        if (detailed == null) {
            return Outcome.of(send(target, message));
        }
        sent.add(new Sent(target.token(), message));
        return detailed;
    }

    /** T49c: answer with the detail a real push service gives (status, service, reason). */
    public void answer(String token, Outcome outcome) {
        outcomes.put(token, outcome);
    }

    public void answer(String token, Result result) {
        answers.put(token, result);
    }

    public List<PushMessage> sentTo(String token) {
        return sent.stream().filter(s -> s.token().equals(token)).map(Sent::message).toList();
    }
}
