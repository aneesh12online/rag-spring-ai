package com.example.harborline.production;

import java.util.List;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** Translates the roles of a user into a filter for the search. */
@Component
public class AccessRules {

    public List<Object> audiences(Authentication user) {
        boolean staff = user.getAuthorities().stream().anyMatch(a -> "ROLE_STAFF".equals(a.getAuthority()));
        return staff ? List.of("public", "internal") : List.of("public");
    }

    Filter.Expression filter(Authentication user) {
        return new FilterExpressionBuilder().in("audience", audiences(user)).build();
    }
}
