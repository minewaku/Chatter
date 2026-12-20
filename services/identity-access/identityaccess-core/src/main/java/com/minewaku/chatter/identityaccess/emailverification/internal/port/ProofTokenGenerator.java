package com.minewaku.chatter.identityaccess.emailverification.internal.port;

/** Makes the secret carried by a mailed link. It must be unguessable, also for someone who has seen other tokens. */
public interface ProofTokenGenerator {

    String generate();
}
