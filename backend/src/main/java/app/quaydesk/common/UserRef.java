package app.quaydesk.common;

import app.quaydesk.user.AppUser;

/** Small embedded view of a user, used wherever a ticket or event points at a person. */
public record UserRef(Long id, String name) {

    public static UserRef of(AppUser user) {
        return user == null ? null : new UserRef(user.getId(), user.getFullName());
    }
}
