package com.ukhanov.realhelpdesk.core.config;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Контракт версии Axelix: property {@code axelix.version} в {@code pom.xml} — источник истины для стартера и плагина,
 * тег образа Master в compose обязан совпадать с ним.
 *
 * <p>
 * Master и starter — один релиз: контракты actuator-эндпоинтов меняются вместе с версией (например, 1.4.0 добавила
 * {@code axelix-quartz} и {@code quartzExecutionHistory}). Обновление только одной стороны даёт либо потерянные
 * эндпоинты в UI, либо несовместимый протокол регистрации. Renovate обновляет docker-тег и maven-property разными PR,
 * поэтому рассинхрон легко проскочит ревью — тест ловит его на {@code mvn test}.
 * </p>
 */
@DisplayName("Версия Axelix: property в pom.xml совпадает с образом Master в compose")
class AxelixVersionConsistencyTest {

    private static final Path POM = Path.of("pom.xml");

    private static final Path COMPOSE = Path.of("infrastructure", "docker-compose.yaml");

    /** Версия Axelix как property — единая точка правки для стартера и maven-плагина. */
    private static final Pattern POM_AXELIX_VERSION = Pattern.compile("<axelix\\.version>([^<]+)</axelix\\.version>");

    /** Тег образа Master в compose-файле. */
    private static final Pattern COMPOSE_MASTER_IMAGE = Pattern.compile(
            "image:\\s*ghcr\\.io/axelixlabs/axelix:([^\\s]+)");

    /** Артефакты Axelix в pom: у каждого версия обязана быть подстановкой {@code ${axelix.version}}. */
    private static final Pattern POM_AXELIX_ARTIFACT = Pattern.compile(
            "<artifactId>(axelix-spring-boot-4-starter|axelix-maven-plugin)</artifactId>"
                    + "\\s*<version>([^<]+)</version>");

    @Test
    @DisplayName("Версия Axelix — корректный semver")
    void axelixVersion_readFromPom_returnsSemver() throws Exception {
        // given
        String version = axelixVersion();

        // when
        // then
        assertThat(version).as("версия Axelix — MAJOR.MINOR.PATCH").matches("\\d+\\.\\d+\\.\\d+");
    }

    @Test
    @DisplayName("Стартер и плагин берут версию из property, а не из литерала")
    void axelixArtifacts_useVersionProperty_noLiterals() throws Exception {
        // given
        String pom = read(POM);

        // when
        List<String> artifacts = new ArrayList<>();
        Matcher matcher = POM_AXELIX_ARTIFACT.matcher(pom);
        while (matcher.find()) {
            artifacts.add(matcher.group(1) + "=" + matcher.group(2));
        }

        // then
        assertThat(artifacts).as("в pom объявлены стартер и maven-плагин Axelix").hasSize(2);
        assertThat(artifacts).allSatisfy(artifact -> assertThat(artifact)
                .as("версия артефакта Axelix должна быть ${axelix.version}")
                .endsWith("=${axelix.version}"));
    }

    @Test
    @DisplayName("Образ Master в compose — той же версии, что property axelix.version")
    void masterImage_matchesPomVersion_returnsEmpty() throws Exception {
        // given
        String expected = axelixVersion();

        // when
        String imageVersion = firstMatch(read(COMPOSE), COMPOSE_MASTER_IMAGE);

        // then
        assertThat(imageVersion)
                .as("тег ghcr.io/axelixlabs/axelix в docker-compose.yaml — рассинхрон с pom.xml "
                        + "(Master и starter обновляются вместе)")
                .isEqualTo(expected);
    }

    private String axelixVersion() throws Exception {
        return firstMatch(read(POM), POM_AXELIX_VERSION);
    }

    private static String read(Path file) throws Exception {
        assertThat(Files.exists(file)).as(file.toString()).isTrue();
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static String firstMatch(String content, Pattern pattern) {
        Matcher matcher = pattern.matcher(content);
        assertThat(matcher.find()).as("нет совпадения с " + pattern).isTrue();
        return matcher.group(1);
    }
}
