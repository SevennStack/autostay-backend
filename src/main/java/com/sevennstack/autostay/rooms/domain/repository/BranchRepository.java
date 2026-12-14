package com.sevennstack.autostay.rooms.domain.repository;

import com.sevennstack.autostay.rooms.domain.dto.Branch;
import com.sevennstack.autostay.rooms.domain.dto.BranchQuery;
import com.sevennstack.autostay.shared.domain.dto.PageResult;
import java.util.Optional;

public interface BranchRepository {
    PageResult<Branch> search(BranchQuery query);
    Optional<Branch> findById(int id);
}
