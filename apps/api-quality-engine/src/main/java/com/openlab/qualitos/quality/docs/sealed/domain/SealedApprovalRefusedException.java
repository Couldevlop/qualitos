package com.openlab.qualitos.quality.docs.sealed.domain;

/**
 * Une approbation scellée que la GED ne reconnaît pas : sceau invérifiable,
 * empreinte qui ne correspond pas au contenu, ancrage absent, ou version qui ne
 * peut pas la recevoir. Rien n'est approuvé ni publié.
 */
public class SealedApprovalRefusedException extends RuntimeException {

    public SealedApprovalRefusedException(String message) {
        super(message);
    }
}
