package com.beentteum.cafe.repository;

import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.json.JsonMapper;

final class CafeVisitPurposes {

    private CafeVisitPurposes() {}

    static List<String> read(JsonMapper mapper, String json) {
        if (json == null) {
            return null;
        }
        var purposes = new ArrayList<String>();
        for (var purpose : mapper.readTree(json)) {
            purposes.add(purpose.asString());
        }
        return List.copyOf(purposes);
    }
}
