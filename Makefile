.PHONY: build run test contracts-test contracts-deploy clean package-macos

BINARY := target/release/nosih

build:
	cargo build --workspace --release

run:
	cargo run --bin nosih -- serve

test:
	cargo test --workspace

contracts-test:
	cd contracts && forge test -vv

contracts-deploy:
	@if [ -f .env ]; then set -a; . ./.env; set +a; fi; \
	: "$${EVM_RPC_URL:?Set EVM_RPC_URL in .env or environment}"; \
	: "$${DEPLOYER_PRIVATE_KEY:?Set DEPLOYER_PRIVATE_KEY in .env or environment}"; \
	cd contracts && forge script script/DeployNosih.s.sol:DeployNosih \
		--rpc-url "$$EVM_RPC_URL" \
		--private-key "$$DEPLOYER_PRIVATE_KEY" \
		--broadcast

clean:
	cargo clean
	cd contracts && forge clean || true
	rm -rf dist Nosih.app

package-macos: build
	chmod +x ./scripts/build-macos-app.sh
	./scripts/build-macos-app.sh --binary "$(BINARY)" --output-dir dist
