package org.ikigaidigital.timedeposit;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/** Hexagonal rules: dependencies point inward (adapter -> application -> domain). */
@AnalyzeClasses(packages = "org.ikigaidigital", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule domainIsPlainJava = noClasses()
            .that().resideInAPackage("..timedeposit.domain..")
            .should().dependOnClassesThat().resideOutsideOfPackages("..timedeposit.domain..", "java..");

    @ArchTest
    static final ArchRule applicationDependsOnlyOnDomainAndTransactions = noClasses()
            .that().resideInAPackage("..timedeposit.application..")
            .should().dependOnClassesThat().resideOutsideOfPackages(
                "..timedeposit.domain..",
                "..timedeposit.application..",
                "java..",
                "org.springframework.transaction.annotation.."
            );

    /** Refactoring in progress: the legacy facade may use the new domain, never the reverse. */
    @ArchTest
    static final ArchRule newCodeDoesNotDependOnLegacyClasses = noClasses()
            .that().resideInAPackage("org.ikigaidigital.timedeposit..")
            .should().dependOnClassesThat().haveFullyQualifiedName("org.ikigaidigital.TimeDeposit")
            .orShould().dependOnClassesThat().haveFullyQualifiedName("org.ikigaidigital.TimeDepositCalculator");

    @ArchTest
    static final ArchRule adaptersAreIndependent = slices()
            .matching("..timedeposit.adapter.(*)..")
            .should().notDependOnEachOther();
}
