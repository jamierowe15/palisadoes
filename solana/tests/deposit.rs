// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
//! Runs the program in Solana's test bank, with the real Token-2022 program and a real Token-2022 extension.
use anchor_lang::{InstructionData, ToAccountMetas};
use anchor_spl::token_2022::spl_token_2022::{
    self,
    extension::{metadata_pointer, BaseStateWithExtensions, ExtensionType, StateWithExtensions},
    state::{Account as TokenState, Mint as MintState},
};
use palisadoes_deposit::{accounts, instruction, ID};
use solana_program_test::{processor, BanksClientError, ProgramTest, ProgramTestContext};
use solana_sdk::{
    account_info::AccountInfo, entrypoint::ProgramResult, instruction::Instruction, program_pack::Pack, pubkey::Pubkey,
    signature::Keypair, signer::Signer, system_instruction, system_program, transaction::Transaction,
};

/// Anchor ties the account list's lifetime to its contents and the test harness does not. The list outlives the call.
fn entry(program: &Pubkey, accounts: &[AccountInfo], data: &[u8]) -> ProgramResult {
    let accounts: &'static [AccountInfo<'static>] = unsafe { std::mem::transmute(accounts) };
    palisadoes_deposit::entry(program, accounts, data)
}

struct Lab {
    ctx: ProgramTestContext,
    mint: Pubkey,
    config: Pubkey,
    customer: Keypair,
    wallet: Pubkey,
}

impl Lab {
    async fn start() -> Self {
        let ctx = ProgramTest::new("palisadoes_deposit", ID, processor!(entry)).start_with_context().await;
        let (mint, wallet, customer) = (Keypair::new(), Keypair::new(), Keypair::new());
        let config = Pubkey::find_program_address(&[b"config"], &ID).0;
        let mut lab = Lab { ctx, mint: mint.pubkey(), config, wallet: wallet.pubkey(), customer };
        let payer = lab.ctx.payer.pubkey();
        let token = spl_token_2022::ID;
        let rent = lab.ctx.banks_client.get_rent().await.unwrap();

        let space = ExtensionType::try_calculate_account_len::<MintState>(&[ExtensionType::MetadataPointer]).unwrap();
        let steps = [
            Instruction {
                program_id: ID,
                accounts: accounts::Initialize { config, payer, system_program: system_program::ID }.to_account_metas(None),
                data: instruction::Initialize { bank: payer }.data(),
            },
            system_instruction::transfer(&payer, &lab.customer.pubkey(), 1_000_000_000),
            system_instruction::create_account(&payer, &lab.mint, rent.minimum_balance(space), space as u64, &token),
            metadata_pointer::instruction::initialize(&token, &lab.mint, Some(config), Some(lab.mint)).unwrap(),
            spl_token_2022::instruction::initialize_mint2(&token, &lab.mint, &config, None, 2).unwrap(),
            system_instruction::create_account(&payer, &lab.wallet, rent.minimum_balance(TokenState::LEN), TokenState::LEN as u64, &token),
            spl_token_2022::instruction::initialize_account3(&token, &lab.wallet, &lab.mint, &lab.customer.pubkey()).unwrap(),
        ];
        lab.send(&steps, &[&mint, &wallet]).await.unwrap();
        lab
    }

    async fn send(&mut self, steps: &[Instruction], signers: &[&Keypair]) -> Result<(), BanksClientError> {
        let blockhash = self.ctx.get_new_latest_blockhash().await.unwrap();
        let mut all = vec![&self.ctx.payer];
        all.extend(signers);
        let tx = Transaction::new_signed_with_payer(steps, Some(&self.ctx.payer.pubkey()), &all, blockhash);
        self.ctx.banks_client.process_transaction(tx).await
    }

    fn mint_step(&self, bank: Pubkey, reference: [u8; 32], amount: u64) -> Instruction {
        Instruction {
            program_id: ID,
            accounts: accounts::MintDeposit {
                config: self.config,
                receipt: Pubkey::find_program_address(&[b"mint", &reference], &ID).0,
                mint: self.mint,
                destination: self.wallet,
                bank,
                token_program: spl_token_2022::ID,
                system_program: system_program::ID,
            }
            .to_account_metas(None),
            data: instruction::MintDeposit { reference, amount }.data(),
        }
    }

    fn redeem_step(&self, reference: [u8; 32], amount: u64) -> Instruction {
        Instruction {
            program_id: ID,
            accounts: accounts::Redeem {
                receipt: Pubkey::find_program_address(&[b"burn", &reference], &ID).0,
                mint: self.mint,
                source: self.wallet,
                customer: self.customer.pubkey(),
                token_program: spl_token_2022::ID,
                system_program: system_program::ID,
            }
            .to_account_metas(None),
            data: instruction::Redeem { reference, amount }.data(),
        }
    }

    async fn supply(&mut self) -> u64 {
        let raw = self.ctx.banks_client.get_account(self.mint).await.unwrap().unwrap();
        let mint = StateWithExtensions::<MintState>::unpack(&raw.data).unwrap();
        assert_eq!(mint.get_extension_types().unwrap(), vec![ExtensionType::MetadataPointer]);
        mint.base.supply
    }
}

#[tokio::test]
async fn mint_and_redeem() {
    let mut lab = Lab::start().await;
    let bank = lab.ctx.payer.pubkey();
    let customer = lab.customer.insecure_clone();
    lab.send(&[lab.mint_step(bank, [1; 32], 1_000)], &[]).await.unwrap();
    lab.send(&[lab.redeem_step([2; 32], 400)], &[&customer]).await.unwrap();
    assert_eq!(lab.supply().await, 600);
}

#[tokio::test]
async fn a_reference_works_once() {
    let mut lab = Lab::start().await;
    let bank = lab.ctx.payer.pubkey();
    let customer = lab.customer.insecure_clone();
    lab.send(&[lab.mint_step(bank, [1; 32], 1_000)], &[]).await.unwrap();
    lab.send(&[lab.mint_step(bank, [1; 32], 1_000)], &[]).await.unwrap_err();
    lab.send(&[lab.redeem_step([1; 32], 100)], &[&customer]).await.unwrap();
    lab.send(&[lab.redeem_step([1; 32], 100)], &[&customer]).await.unwrap_err();
    assert_eq!(lab.supply().await, 900);
}

#[tokio::test]
async fn only_the_bank_mints_and_never_nothing() {
    let mut lab = Lab::start().await;
    let bank = lab.ctx.payer.pubkey();
    let customer = lab.customer.insecure_clone();
    lab.send(&[lab.mint_step(customer.pubkey(), [1; 32], 1_000)], &[&customer]).await.unwrap_err();
    lab.send(&[lab.mint_step(bank, [1; 32], 0)], &[]).await.unwrap_err();
    assert_eq!(lab.supply().await, 0);
}
