package com.personalfinance.service;

import com.personalfinance.exception.BusinessConflictException;
import com.personalfinance.exception.ResourceNotFoundException;
import com.personalfinance.model.Account;
import com.personalfinance.repository.AccountRepository;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountWriteGuard {
    private final AccountRepository accounts;
    private final AuthenticatedUser owner;

    public AccountWriteGuard(AccountRepository accounts, AuthenticatedUser owner) {
        this.accounts = accounts;
        this.owner = owner;
    }

    /** First account read in a posting transaction. Hold the lock through validation and effect insertion. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Account lockActive(long id) {
        var account = accounts.lockOwned(owner.id(), id).orElseThrow(ResourceNotFoundException::new);
        if (account.isArchived()) throw new BusinessConflictException();
        return account;
    }
}
