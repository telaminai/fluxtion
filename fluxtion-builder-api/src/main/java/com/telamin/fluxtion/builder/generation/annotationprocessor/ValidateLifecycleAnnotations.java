/*
 * Copyright: © 2025. Gregory Higgins <greg.higgins@v12technology.com>
 * SPDX-License-Identifier: AGPL-3.0-only
 */

package com.telamin.fluxtion.builder.generation.annotationprocessor;

import com.google.auto.service.AutoService;
import com.telamin.fluxtion.runtime.annotations.*;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ExecutableType;
import javax.lang.model.type.TypeKind;
import javax.tools.Diagnostic;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

@AutoService(Processor.class)
public class ValidateLifecycleAnnotations extends AbstractProcessor {
    /**
     * Named, not referenced: this processor also runs where the runtime on the class path predates the annotation.
     */
    static final String AFTER_FAILED_EVENT = "com.telamin.fluxtion.runtime.annotations.AfterFailedEvent";

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        for (TypeElement annotation : annotations) {
            if (annotation.getQualifiedName().contentEquals(AFTER_FAILED_EVENT)) {
                validateFailureHooks(roundEnv.getElementsAnnotatedWith(annotation));
                continue;
            }
            Set<? extends Element> annotatedElements = roundEnv.getElementsAnnotatedWith(annotation);
            Set<? extends Element> typeElements = annotatedElements.stream()
                    .filter(element ->
                            ((ExecutableType) element.asType()).getParameterTypes().size() != 0
                                    || !element.getModifiers().contains(Modifier.PUBLIC)
                    )
                    .collect(Collectors.toSet());

            typeElements.forEach(element ->
                    processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                            "[fluxtion-substrate-lint] lifecycle method must be public"
                                    + " and take no arguments."
                                    + " Failing method: " + ((ExecutableElement) element).getSimpleName(), element));
        }
        return false;
    }

    /** A failure hook is public, not static, void, and takes no parameters or one {@code java.lang.Throwable}. */
    private void validateFailureHooks(Set<? extends Element> hooks) {
        for (Element element : hooks) {
            ExecutableType type = (ExecutableType) element.asType();
            boolean shape = element.getModifiers().contains(Modifier.PUBLIC)
                    && !element.getModifiers().contains(Modifier.STATIC)
                    && type.getReturnType().getKind() == TypeKind.VOID
                    && (type.getParameterTypes().isEmpty()
                    || (type.getParameterTypes().size() == 1
                    && type.getParameterTypes().get(0).toString().equals("java.lang.Throwable")));
            if (!shape) {
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "[fluxtion-substrate-lint] @AfterFailedEvent method must be public void and not static,"
                                + " with no parameters or one Throwable."
                                + " Failing method: " + ((ExecutableElement) element).getSimpleName(), element);
            }
        }
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        Set<String> supportedAnnotations = new HashSet<>();
        supportedAnnotations.add(AfterEvent.class.getCanonicalName());
        supportedAnnotations.add(AfterTrigger.class.getCanonicalName());
        supportedAnnotations.add(Initialise.class.getCanonicalName());
        supportedAnnotations.add(OnBatchEnd.class.getCanonicalName());
        supportedAnnotations.add(OnBatchPause.class.getCanonicalName());
        // @OnTrigger is handled by ValidateOnTriggerAnnotations — that one
        // does the full check (public + boolean return + zero args) with
        // a more specific diagnostic message. Including it here too would
        // shadow the OnTrigger-specific message under the generic
        // "lifecycle method..." text and prevent the editor's quick-fix
        // actions for the boolean-return case from matching.
        supportedAnnotations.add(TearDown.class.getCanonicalName());
        supportedAnnotations.add(AFTER_FAILED_EVENT);
        return supportedAnnotations;
    }
}
