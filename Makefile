# Filename: Makefile
# Created on: November 14, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>

.DEFAULT_GOAL := help
GRADLE := ./gradlew
ADB ?= adb
DEB_DIR := desktopApp/build/compose/binaries/main/deb

.PHONY: help install-hooks run run-dev fmt quality check test package install-deb android device-test licenses clean

help: ## Show the available commands
	@grep -E '^[a-zA-Z_-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  \033[35m%-14s\033[0m %s\n", $$1, $$2}'

install-hooks: ## Enable the git pre-commit hook (headers, style, format, detekt, compiler warnings)
	git config core.hooksPath .githooks
	chmod +x .githooks/pre-commit

run: ## Run the desktop app with your own data (the same folder as the installed app)
	$(GRADLE) :desktopApp:run

DEV_DIR ?= build/dev-run

run-dev: ## Run the desktop app on a new, empty data folder (build/dev-run), leaving your data alone
	rm -rf $(DEV_DIR)
	mkdir -p $(DEV_DIR)/data $(DEV_DIR)/config
	MIND_DATA_DIR=$(abspath $(DEV_DIR))/data MIND_CONFIG_DIR=$(abspath $(DEV_DIR))/config MIND_UPDATE_CHECK=0 \
		$(GRADLE) :desktopApp:run

fmt: ## Format the Kotlin files with Spotless
	$(GRADLE) spotlessApply

quality: ## Count the code issues: headers, style, format, detekt and compiler warnings
	scripts/quality.sh

check: ## File headers, style guide, Spotless, detekt, tests, coverage and the builds
	scripts/check-headers.sh
	scripts/check-ui-style.sh
	$(GRADLE) spotlessCheck detekt allTests koverVerify :desktopApp:build :androidApp:assembleDebug

test: ## Tests only
	$(GRADLE) allTests

package: ## Build the .deb
	$(GRADLE) :desktopApp:packageDeb
	@ls $(DEB_DIR)/*.deb

install-deb: package ## Build and install the .deb on this machine
	sudo apt install -y --reinstall ./$(DEB_DIR)/*.deb

android: ## Install the Android app on the connected device or emulator and open it
	$(GRADLE) :androidApp:installDebug
	$(ADB) shell am start -n com.luk3rr.mind/com.luk3rr.mind.android.MainActivity

device-test: ## Run the instrumented tests on the connected device or emulator
	$(GRADLE) :data:connectedAndroidDeviceTest :androidApp:connectedDebugAndroidTest

licenses: ## Write the dependency license report of the desktop app
	$(GRADLE) :desktopApp:generateLicenseReport

clean: ## Remove the Gradle build output
	$(GRADLE) clean
