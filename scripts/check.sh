#!/usr/bin/env bash
set -euo pipefail

BASE="http://localhost:8080"
PASS=0
FAIL=0

check() {
    local name="$1"
    local expected="$2"
    local actual="$3"
    if [ "$actual" = "$expected" ]; then
        echo "OK   $name ($actual)"
        PASS=$((PASS + 1))
    else
        echo "FAIL $name (ожидали $expected, получили $actual)"
        FAIL=$((FAIL + 1))
    fi
}

echo "=== Автопроверка системы «Книжный магазин» ==="

code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/health")
check "GET /health" "200" "$code"

code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/buyers")
check "GET /buyers" "200" "$code"

code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/buyers/99999")
check "GET /buyers/99999 (несуществующий)" "404" "$code"

code=$(curl -s -o /dev/null -w "%{http_code}" -X POST "$BASE/book-orders" \
  -H "Content-Type: application/json" \
  -d '{"buyerId":99999,"bookTitle":"Тест","copies":1}')
check "POST /book-orders с несуществующим покупателем" "400" "$code"

code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/book-orders")
check "GET /book-orders" "200" "$code"

code=$(curl -s -o /dev/null -w "%{http_code}" "$BASE/notifications")
check "GET /notifications" "200" "$code"

echo "=== ИТОГ: PASS=$PASS, FAIL=$FAIL ==="
[ "$FAIL" -eq 0 ]
