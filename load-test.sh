#!/bin/bash
# Load test script for the Polling Engine
# Simulates N concurrent voters, with some switching votes,
# and verifies final counts match expected totals.

BASE_URL="${1:-http://localhost:8080}"
POLL_CODE="FT2024"
NUM_USERS=50
OPTIONS=("opt_001a" "opt_001b" "opt_001c" "opt_001d")

echo "=== Polling Engine Load Test ==="
echo "Base URL: $BASE_URL"
echo "Poll: $POLL_CODE"
echo "Users: $NUM_USERS"
echo ""

# Phase 1: Each user votes for a random option
echo "--- Phase 1: Initial votes ($NUM_USERS users) ---"
declare -A user_votes
pids=()

for i in $(seq 1 $NUM_USERS); do
    option_idx=$((RANDOM % ${#OPTIONS[@]}))
    option="${OPTIONS[$option_idx]}"
    user_votes["user_$i"]="$option"

    curl -s -X POST "$BASE_URL/api/polls/$POLL_CODE/vote" \
        -H "Content-Type: application/json" \
        -d "{\"userId\": \"user_$i\", \"optionId\": \"$option\"}" > /dev/null &
    pids+=($!)
done

# Wait for all initial votes
for pid in "${pids[@]}"; do
    wait $pid
done
echo "All initial votes cast."

# Phase 2: 30% of users switch their vote
SWITCH_COUNT=$((NUM_USERS * 30 / 100))
echo ""
echo "--- Phase 2: Vote switches ($SWITCH_COUNT users) ---"
pids=()

for i in $(seq 1 $SWITCH_COUNT); do
    current="${user_votes["user_$i"]}"
    # Pick a different option
    new_option_idx=$(( (RANDOM % (${#OPTIONS[@]} - 1)) + 1 ))
    new_option="${OPTIONS[$new_option_idx]}"
    if [ "$new_option" = "$current" ]; then
        new_option="${OPTIONS[0]}"
    fi
    user_votes["user_$i"]="$new_option"

    curl -s -X POST "$BASE_URL/api/polls/$POLL_CODE/vote" \
        -H "Content-Type: application/json" \
        -d "{\"userId\": \"user_$i\", \"optionId\": \"$new_option\"}" > /dev/null &
    pids+=($!)
done

for pid in "${pids[@]}"; do
    wait $pid
done
echo "All vote switches done."

# Phase 3: 10% of users retract their vote
RETRACT_COUNT=$((NUM_USERS * 10 / 100))
echo ""
echo "--- Phase 3: Vote retractions ($RETRACT_COUNT users) ---"
pids=()

retract_start=$((NUM_USERS - RETRACT_COUNT + 1))
for i in $(seq $retract_start $NUM_USERS); do
    unset "user_votes[user_$i]"

    curl -s -X DELETE "$BASE_URL/api/polls/$POLL_CODE/vote" \
        -H "X-User-Id: user_$i" > /dev/null &
    pids+=($!)
done

for pid in "${pids[@]}"; do
    wait $pid
done
echo "All retractions done."

# Phase 4: Calculate expected counts from our tracking
echo ""
echo "--- Phase 4: Verification ---"
declare -A expected_counts
for opt in "${OPTIONS[@]}"; do
    expected_counts[$opt]=0
done

for user in "${!user_votes[@]}"; do
    opt="${user_votes[$user]}"
    expected_counts[$opt]=$(( ${expected_counts[$opt]} + 1 ))
done

expected_total=0
for opt in "${OPTIONS[@]}"; do
    expected_total=$((expected_total + ${expected_counts[$opt]}))
done

echo "Expected counts:"
for opt in "${OPTIONS[@]}"; do
    echo "  $opt: ${expected_counts[$opt]}"
done
echo "  Total: $expected_total"

# Fetch actual results
echo ""
echo "Actual results from API:"
RESULTS=$(curl -s "$BASE_URL/api/polls/$POLL_CODE/results")
echo "$RESULTS" | python3 -m json.tool 2>/dev/null || echo "$RESULTS"

# Verify
ACTUAL_TOTAL=$(echo "$RESULTS" | python3 -c "import sys,json; print(json.load(sys.stdin)['totalVotes'])" 2>/dev/null)

echo ""
if [ "$ACTUAL_TOTAL" = "$expected_total" ]; then
    echo "PASS: Total votes match (expected=$expected_total, actual=$ACTUAL_TOTAL)"
else
    echo "FAIL: Total votes mismatch (expected=$expected_total, actual=$ACTUAL_TOTAL)"
fi
