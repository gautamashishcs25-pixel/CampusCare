package com.campuscare.model;

import java.time.LocalDate;

/**
 * Represents an ownership claim submitted by a user against a reported item.
 * Maps directly to the {@code claims} database table.
 */
public class Claim {

    private int claimId;
    private int itemId;
    private int claimantId;
    private LocalDate claimDate;
    private ClaimStatus claimStatus;

    /**
     * Constructs a newly submitted, unpersisted claim with default status
     * {@link ClaimStatus#PENDING} and the current date.
     *
     * @param itemId     the ID of the item being claimed
     * @param claimantId the user ID of the person submitting the claim
     */
    public Claim(int itemId, int claimantId) {
        this(0, itemId, claimantId, LocalDate.now(), ClaimStatus.PENDING);
    }

    /**
     * Constructs a newly submitted, unpersisted claim with an explicit date and
     * status.
     *
     * @param itemId      the ID of the item being claimed
     * @param claimantId  the user ID of the person submitting the claim
     * @param claimDate   the date the claim was submitted
     * @param claimStatus the initial claim review status
     */
    public Claim(int itemId, int claimantId, LocalDate claimDate, ClaimStatus claimStatus) {
        this(0, itemId, claimantId, claimDate, claimStatus);
    }

    /**
     * Constructs a claim loaded from the database with all persisted fields.
     *
     * @param claimId     the database-generated claim ID
     * @param itemId      the ID of the item being claimed
     * @param claimantId  the user ID of the person who submitted the claim
     * @param claimDate   the date the claim was submitted
     * @param claimStatus the current claim review status
     */
    public Claim(int claimId, int itemId, int claimantId, LocalDate claimDate, ClaimStatus claimStatus) {
        this.claimId = claimId;
        this.itemId = itemId;
        this.claimantId = claimantId;
        this.claimDate = claimDate;
        this.claimStatus = claimStatus;
    }

    /**
     * Returns the unique claim ID.
     *
     * @return the claim ID, or {@code 0} if not yet persisted
     */
    public int getClaimId() {
        return claimId;
    }

    /**
     * Sets the unique claim ID.
     *
     * @param claimId the database-generated claim ID
     */
    public void setClaimId(int claimId) {
        this.claimId = claimId;
    }

    /**
     * Returns the ID of the claimed item.
     *
     * @return the item ID
     */
    public int getItemId() {
        return itemId;
    }

    /**
     * Sets the ID of the claimed item.
     *
     * @param itemId the item ID
     */
    public void setItemId(int itemId) {
        this.itemId = itemId;
    }

    /**
     * Returns the user ID of the claimant.
     *
     * @return the claimant's user ID
     */
    public int getClaimantId() {
        return claimantId;
    }

    /**
     * Sets the user ID of the claimant.
     *
     * @param claimantId the claimant's user ID
     */
    public void setClaimantId(int claimantId) {
        this.claimantId = claimantId;
    }

    /**
     * Returns the date the claim was submitted.
     *
     * @return the claim date
     */
    public LocalDate getClaimDate() {
        return claimDate;
    }

    /**
     * Sets the date the claim was submitted.
     *
     * @param claimDate the claim date
     */
    public void setClaimDate(LocalDate claimDate) {
        this.claimDate = claimDate;
    }

    /**
     * Returns the current review status of the claim.
     *
     * @return the claim status
     */
    public ClaimStatus getClaimStatus() {
        return claimStatus;
    }

    /**
     * Updates the review status of the claim.
     *
     * @param claimStatus the updated claim status
     */
    public void setClaimStatus(ClaimStatus claimStatus) {
        this.claimStatus = claimStatus;
    }

    /**
     * Returns a formatted string representation of this claim.
     *
     * @return a summary string containing the claim's fields
     */
    @Override
    public String toString() {
        return "Claim{"
                + "claimId=" + claimId
                + ", itemId=" + itemId
                + ", claimantId=" + claimantId
                + ", claimDate=" + claimDate
                + ", claimStatus=" + claimStatus
                + '}';
    }
}
