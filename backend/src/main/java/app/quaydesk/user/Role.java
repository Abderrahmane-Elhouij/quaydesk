package app.quaydesk.user;

public enum Role {
    /** Support lead: manages the team, imports tickets, runs jobs, can reassign anything. */
    ADMIN,
    /** Works the queue: can pick up unassigned tickets and update the ones assigned to them. */
    AGENT
}
