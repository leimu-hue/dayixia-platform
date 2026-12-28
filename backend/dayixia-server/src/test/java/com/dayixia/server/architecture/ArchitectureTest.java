package com.dayixia.server.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分层与模块依赖门禁：把 AGENTS/架构文档里的依赖方向变成可执行检查。
 *
 * <p>只扫描主代码类，不扫描测试类；新增模块或跨模块调用若违反约定，在单测阶段失败。
 */
class ArchitectureTest {

    private static JavaClasses productionClasses;

    @BeforeAll
    static void importProductionClasses() {
        productionClasses = new ClassFileImporter()
                .withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages("com.dayixia");
    }

    @Test
    void cacheMustNotDependOnBusinessModulesOrServer() {
        noClasses().that().resideInAPackage("com.dayixia.cache..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.dayixia.ai..",
                        "com.dayixia.user..",
                        "com.dayixia.message..",
                        "com.dayixia.fileresource..",
                        "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void aiMustNotDependOnUserMessageOrServer() {
        noClasses().that().resideInAPackage("com.dayixia.ai..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.dayixia.user..", "com.dayixia.message..", "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void userMustNotDependOnAiMessageOrServer() {
        noClasses().that().resideInAPackage("com.dayixia.user..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.dayixia.ai..", "com.dayixia.message..", "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void messageMustNotDependOnBusinessModulesOrServer() {
        noClasses().that().resideInAPackage("com.dayixia.message..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.dayixia.ai..",
                        "com.dayixia.user..",
                        "com.dayixia.cache..",
                        "com.dayixia.fileresource..",
                        "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void fileResourceMustNotDependOnOtherModules() {
        noClasses().that().resideInAPackage("com.dayixia.fileresource..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.dayixia.ai..",
                        "com.dayixia.user..",
                        "com.dayixia.message..",
                        "com.dayixia.cache..",
                        "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void commonMustNotDependOnOtherModules() {
        noClasses().that().resideInAPackage("com.dayixia.common..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.dayixia.ai..",
                        "com.dayixia.user..",
                        "com.dayixia.message..",
                        "com.dayixia.cache..",
                        "com.dayixia.fileresource..",
                        "com.dayixia.server..")
                .check(productionClasses);
    }

    @Test
    void crossModuleUseOfFileResourceMustStayInsideApiContract() {
        List<String> violations = new ArrayList<>();
        for (JavaClass source : productionClasses) {
            String sourcePackage = source.getPackageName();
            boolean sourceIsFileResource = sourcePackage.startsWith("com.dayixia.fileresource");
            if (sourceIsFileResource || !sourcePackage.startsWith("com.dayixia.")) {
                continue;
            }
            for (var dependency : source.getDirectDependenciesFromSelf()) {
                String targetPackage = dependency.getTargetClass().getPackageName();
                if (targetPackage.startsWith("com.dayixia.fileresource")
                        && !targetPackage.startsWith("com.dayixia.fileresource.api")) {
                    violations.add(source.getName() + " -> " + dependency.getTargetClass().getName());
                }
            }
        }
        assertThat(violations)
                .as("跨模块只能依赖 dayixia-file-resource 的 api 契约")
                .isEmpty();
    }

    @Test
    void messageSourceMustOnlyBeUsedByMessageHelper() {
        List<String> violations = new ArrayList<>();
        for (JavaClass source : productionClasses) {
            if (source.getName().equals("com.dayixia.common.i18n.MessageHelper")) {
                continue;
            }
            for (var dependency : source.getDirectDependenciesFromSelf()) {
                String targetName = dependency.getTargetClass().getName();
                if (targetName.equals("org.springframework.context.MessageSource")
                        || targetName.equals("org.springframework.context.support.ResourceBundleMessageSource")
                        || targetName.equals("org.springframework.context.support.StaticMessageSource")) {
                    violations.add(source.getName() + " -> " + targetName);
                }
            }
        }
        assertThat(violations)
                .as("业务代码只能通过 MessageHelper 解析国际化文案")
                .isEmpty();
    }

    @Test
    void controllersMustNotDependOnMappersOrEntities() {
        noClasses().that().areAnnotatedWith(RestController.class)
                .or().areAnnotatedWith(Controller.class)
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.dayixia..mapper..", "com.dayixia..entity..")
                .check(productionClasses);
    }

    @Test
    void entitiesMustNotTouchIoCollaboratorsOrBusinessExceptions() {
        noClasses().that().resideInAPackage("com.dayixia..entity..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "java.io..",
                        "java.nio.file..",
                        "org.springframework.web..",
                        "com.dayixia..service..",
                        "com.dayixia..impl..",
                        "com.dayixia..mapper..",
                        "com.dayixia.common.exception..")
                .check(productionClasses);
    }
}
