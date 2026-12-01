package com.smartcity.search;

import com.smartcity.entity.BaseEntity;
import java.util.List;

public interface SearchStrategy {
    List<BaseEntity> search(String query);
}
