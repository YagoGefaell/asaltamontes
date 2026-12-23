package io.github.yagogefaell.asaltamontes.common.i18n;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import io.github.yagogefaell.asaltamontes.common.exceptions.BadRequestException;
import io.github.yagogefaell.asaltamontes.common.exceptions.InvalidUsernameOrPasswordException;
import io.github.yagogefaell.asaltamontes.user.domain.SupportedLocales;

/** T131c: the server texts in every supported language, and the language of a request. */
class ServerMessagesTest {

    private static final Locale EN = Locale.forLanguageTag("en");
    private static final Pattern ARG = Pattern.compile("\\{(\\d+)}");

    private static Properties load(String file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = new InputStreamReader(ServerMessagesTest.class.getResourceAsStream("/" + file), StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        return properties;
    }

    private static Set<String> args(String text) {
        Set<String> args = new TreeSet<>();
        Matcher matcher = ARG.matcher(text);
        while (matcher.find()) {
            args.add(matcher.group(1));
        }
        return args;
    }

    @Test
    void everyLanguageHasTheSameKeysAndArguments_asSpanish() throws IOException {
        Properties spanish = load("messages.properties");
        for (String language : SupportedLocales.ALL) {
            if (language.equals(SupportedLocales.DEFAULT)) {
                continue;
            }
            Properties other = load("messages_" + language + ".properties");
            assertThat(other.stringPropertyNames()).as(language).isEqualTo(spanish.stringPropertyNames());
            for (String key : spanish.stringPropertyNames()) {
                assertThat(args(other.getProperty(key))).as(language + " " + key).isEqualTo(args(spanish.getProperty(key)));
            }
        }
    }

    /** With arguments the text goes through MessageFormat, where a lone quote swallows what follows. */
    @Test
    void aTextWithArguments_writesItsQuotesDoubled() throws IOException {
        for (String file : new String[] {"messages.properties", "messages_en.properties"}) {
            Properties properties = load(file);
            for (String key : properties.stringPropertyNames()) {
                String text = properties.getProperty(key);
                if (!args(text).isEmpty()) {
                    assertThat(text.replace("''", "")).as(file + " " + key).doesNotContain("'");
                }
            }
        }
    }

    @Test
    void theLanguageOfARequest_isItsAcceptLanguage_amongTheSupportedOnes_orSpanish() {
        assertThat(ServerMessages.locale(request(null)).getLanguage()).isEqualTo("es");
        assertThat(ServerMessages.locale(request("en-GB,en;q=0.9")).getLanguage()).isEqualTo("en");
        assertThat(ServerMessages.locale(request("es-ES,es;q=0.9,en;q=0.8")).getLanguage()).isEqualTo("es");
        assertThat(ServerMessages.locale(request("fr-FR,fr;q=0.9")).getLanguage()).isEqualTo("es");
        assertThat(ServerMessages.locale(request("fr-FR,en;q=0.5")).getLanguage()).isEqualTo("en");
    }

    @Test
    void theSavedLanguage_nullOrUnknownIsSpanish() {
        assertThat(ServerMessages.locale((String) null).getLanguage()).isEqualTo("es");
        assertThat(ServerMessages.locale("xx").getLanguage()).isEqualTo("es");
        assertThat(ServerMessages.locale("en")).isEqualTo(EN);
    }

    @Test
    void anErrorByKey_staysInSpanishForLogs_andResolvesInEnglish() {
        BadRequestException ex = new BadRequestException(MessageKey.of("user.locale.unsupported"));

        assertThat(ex.getMessage()).isEqualTo("Idioma no disponible");
        assertThat(ServerMessages.get(EN, ex.getMessageKey())).isEqualTo("Language not available");
        assertThat(new InvalidUsernameOrPasswordException().getMessage()).isEqualTo("La usuaria o la contraseña no son correctas");
        assertThat(ServerMessages.get(EN, "auth.rateLimit", "30")).isEqualTo("Too many attempts. Try again in 30 seconds");
        assertThat(ServerMessages.get(EN, "mail.verify.note", "24")).contains("didn't");
        // A missing key never breaks the answer
        assertThat(ServerMessages.get(EN, "no.such.key")).isEqualTo("no.such.key");
    }

    private static MockHttpServletRequest request(String acceptLanguage) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        return request;
    }
}
