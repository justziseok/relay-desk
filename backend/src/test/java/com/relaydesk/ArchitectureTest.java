package com.relaydesk;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ArchitectureTest {
    private static final List<String> CONTEXTS =
            List.of("auth", "chat", "gateway", "guard", "usage", "template", "audit");

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.relaydesk");

    @Test
    @DisplayName("domain은 application, adapter, config, Spring을 모른다")
    void domainIsPure() {
        noClasses().that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..application..", "..adapter..", "..config..", "org.springframework..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("application은 adapter를 모른다")
    void applicationDoesNotKnowAdapters() {
        noClasses().that().resideInAPackage("..application..")
                .should().dependOnClassesThat().resideInAPackage("..adapter..")
                .check(CLASSES);
    }

    @Test
    @DisplayName("다른 컨텍스트의 domain, adapter, config를 import하지 않는다 (application만 호출)")
    void contextsTalkThroughApplication() {
        for (String context : CONTEXTS) {
            String root = "com.relaydesk." + context;
            noClasses().that().resideOutsideOfPackage(root + "..")
                    .should().dependOnClassesThat()
                    .resideInAnyPackage(root + ".domain..", root + ".adapter..", root + ".config..")
                    .check(CLASSES);
        }
    }

    @Test
    @DisplayName("application(하위 도메인 패키지 포함) 바로 아래에는 UseCase만 둔다")
    void onlyUseCasesAtApplicationRoot() {
        classes().that().resideInAPackage("com.relaydesk.*.application..")
                .and().resideOutsideOfPackages("..dto..", "..service..", "..util..", "..port..")
                .and().areTopLevelClasses()
                .should().haveSimpleNameEndingWith("UseCase")
                .allowEmptyShould(true)
                .check(CLASSES);
    }

    @Test
    @DisplayName("common은 업무 컨텍스트를 모른다")
    void commonDoesNotKnowContexts() {
        String[] contextPackages = CONTEXTS.stream().map(c -> "com.relaydesk." + c + "..").toArray(String[]::new);
        noClasses().that().resideInAPackage("com.relaydesk.common..")
                .should().dependOnClassesThat().resideInAnyPackage(contextPackages)
                .check(CLASSES);
    }
}
