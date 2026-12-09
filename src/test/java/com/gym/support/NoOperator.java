package com.gym.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opts a test out of {@link AdminOperator}, so it runs with nobody signed in.
 *
 * <p>Without this the autodetected extension would sign in an admin for every test, and a test that
 * means to prove the default refusal could be rescued by it without anyone noticing.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface NoOperator {
}
