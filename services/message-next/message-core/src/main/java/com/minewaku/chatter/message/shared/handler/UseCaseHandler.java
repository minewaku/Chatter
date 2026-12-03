package com.minewaku.chatter.message.shared.handler;

@FunctionalInterface
public interface UseCaseHandler<C, R> {

    R handle(C command);
}
