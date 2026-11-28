# Filename: Makefile
# Created on: November 14, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>

.DEFAULT_GOAL := help
PNPM := corepack pnpm

LOG := $(HOME)/.config/mind/logs/mind.log
GRADLE := cd kmp && ./gradlew
ADB ?= adb

.PHONY: help install install-hooks pre-commit dev dev-debug logs check fmt test e2e package verify-deb install-deb clean kmp-run kmp-android kmp-device-test kmp-fmt kmp-check kmp-licenses kmp-clean check-all

help: ## Show the available commands
	@grep -E '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  \033[35m%-12s\033[0m %s\n", $$1, $$2}'

install: ## Install the dependencies
	$(PNPM) install

install-hooks: ## Enable the git pre-commit hook (formatting, lint and headers of staged files)
	git config core.hooksPath .githooks
	chmod +x .githooks/pre-commit

pre-commit: ## Run the pre-commit checks on the staged files
	.githooks/pre-commit

dev: ## Run the app with hot reload
	$(PNPM) dev

dev-debug: ## Run the app with debug logs (SQL statements, every IPC call)
	MIND_LOG_LEVEL=debug $(PNPM) dev

logs: ## Follow the app log (~/.config/mind/logs/mind.log), also written when opened from the menu
	@mkdir -p $(dir $(LOG)) && touch $(LOG) && tail -n 100 -f $(LOG)

check: ## Lint, formatting, types and unit tests with coverage
	$(PNPM) lint && $(PNPM) format:check && $(PNPM) typecheck && $(PNPM) test --coverage

fmt: ## Format all files with Prettier (what check only verifies)
	$(PNPM) format

test: ## Unit tests only
	$(PNPM) test

e2e: ## End-to-end tests (Playwright driving Electron; needs a display or xvfb)
	xvfb-run -a $(PNPM) e2e

package: ## Build the .deb in dist/
	$(PNPM) package

verify-deb: ## Check the .deb (metadata, contents, size limits, lintian)
	scripts/verify-deb.sh

install-deb: package ## Build and install the .deb on this machine
	sudo apt install -y ./dist/mind_amd64.deb

clean: ## Remove build output
	rm -rf out dist coverage test-results

kmp-run: ## Run the multiplatform desktop app (kmp/)
	$(GRADLE) :desktopApp:run

kmp-android: ## Install the Android app on the connected device or emulator and open it
	$(GRADLE) :androidApp:installDebug
	$(ADB) shell am start -n com.luk3rr.mind/com.luk3rr.mind.android.MainActivity

kmp-device-test: ## Run the instrumented tests on the connected device or emulator (Android SQLite and the PDF reader ink)
	$(GRADLE) :data:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest

kmp-fmt: ## Format the Kotlin files of kmp/ with Spotless
	$(GRADLE) spotlessApply

kmp-check: ## Spotless, detekt, tests, coverage and the Android debug build of kmp/
	$(GRADLE) spotlessCheck detekt allTests koverVerify :androidApp:assembleDebug

kmp-licenses: ## Write the dependency license report of the desktop app
	$(GRADLE) :desktopApp:generateLicenseReport

kmp-clean: ## Remove the Gradle build output of kmp/
	$(GRADLE) clean

check-all: check kmp-check ## The whole verification: Electron (make check) and kmp/ (make kmp-check)
