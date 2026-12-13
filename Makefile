.PHONY: help check test-java test-unit test-immunity docs-check

help:
	@echo "Targets: check, test-java, test-unit, test-immunity, docs-check"

check: test-java test-unit test-immunity docs-check

test-java:
	@mkdir -p out/test-classes
	@javac --release 11 -d out/test-classes src/com/ooxxcc/nfctoggle/CardRingRouter.java tests/CardRingRouterTest.java
	@java -cp out/test-classes com.ooxxcc.nfctoggle.CardRingRouterTest

test-unit:
	python3 -m unittest discover -s tests -p "test_*.py" -v

test-immunity:
	@bash -n build.sh
	@if [ -d .git ]; then \
		for p in .env out/NfcCardToggle.apk out/keystore.jks .envs/config/build.env; do \
			git -c core.excludesFile=/dev/null check-ignore -q "$$p" || { echo "NOT IGNORED: $$p"; exit 1; }; \
		done; \
	else \
		python3 -c 'from pathlib import Path; gi=Path(".gitignore").read_text(); req=["/.envs/",".env","out/","*.apk","*.jks"]; miss=[r for r in req if r not in gi]; assert not miss, miss'; \
	fi && echo "test-immunity OK"

docs-check:
	python3 -c 'from pathlib import Path; req=["README.md","README.en.md","LICENSE","NOTICE","SECURITY.md","CONTRIBUTING.md","CHANGELOG.md","ROADMAP.md","CODE_OF_CONDUCT.md","Makefile","docs/INDEX.md","docs/assets/architecture-overview.svg"]; missing=[f for f in req if not Path(f).is_file()]; assert not missing, missing; print("docs-check OK")'
