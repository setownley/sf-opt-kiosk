package com.smartfuel.service.repository;

import com.smartfuel.service.sqlite.models.RewardCardDiscount;

import java.util.List;

public interface IRewardCardDiscountRepository {

    long[] addAll(List<RewardCardDiscount> paramList);

    void update(RewardCardDiscount param);

    void delete(RewardCardDiscount paramList);

    List<RewardCardDiscount> GetByTransaction(long transactionId);
}