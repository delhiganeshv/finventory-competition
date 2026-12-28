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

    // An outstanding event can move to a different currency after creation.
    public String originalCurrency(long userId, long accountId) {
        return accounts.findByUserIdAndId(userId, accountId).orElseThrow(ResourceNotFoundException::new).getCurrency();
    }

    /** First account read in a posting transaction. Hold the lock through validation and effect insertion. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Account lockActive(long id) {
        return lockActive(owner.id(), id);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Account lockActive(long userId, long id) {
        var account = accounts.lockOwned(userId, id).orElseThrow(ResourceNotFoundException::new);
        if (account.isArchived()) throw new BusinessConflictException();
        return account;
    }
}
