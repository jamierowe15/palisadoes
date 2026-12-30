// SPDX-FileCopyrightText: 2026 Jamie Rowe
// SPDX-License-Identifier: MIT
//! Tokenized deposits on Solana. The rules match the Ethereum contract: a payment reference can mint once and
//! burn once, ever. Here that is enforced by creating a receipt account at an address derived from the reference,
//! because the same address cannot be created twice.
use anchor_lang::prelude::*;
use anchor_spl::token_interface::{self, Burn, Mint, MintTo, TokenAccount, TokenInterface};

declare_id!("9gQTbYgi8NeshLYsCvuKPeKv28bUbDZQQVvNAdcV2URZ");

#[program]
pub mod palisadoes_deposit {
    use super::*;

    /// Names the only key that may mint. The token's own mint authority is this program, not a person.
    pub fn initialize(ctx: Context<Initialize>, bank: Pubkey) -> Result<()> {
        ctx.accounts.config.bank = bank;
        ctx.accounts.config.bump = ctx.bumps.config;
        Ok(())
    }

    pub fn mint_deposit(ctx: Context<MintDeposit>, reference: [u8; 32], amount: u64) -> Result<()> {
        require!(amount > 0, DepositError::ZeroAmount);
        ctx.accounts.receipt.amount = amount;
        let seeds: &[&[&[u8]]] = &[&[b"config", &[ctx.accounts.config.bump]]];
        token_interface::mint_to(
            CpiContext::new_with_signer(
                ctx.accounts.token_program.to_account_info(),
                MintTo {
                    mint: ctx.accounts.mint.to_account_info(),
                    to: ctx.accounts.destination.to_account_info(),
                    authority: ctx.accounts.config.to_account_info(),
                },
                seeds,
            ),
            amount,
        )?;
        emit!(Minted { reference, amount });
        Ok(())
    }

    /// The customer signs their own redemption. The bank pays out only after it sees this event.
    pub fn redeem(ctx: Context<Redeem>, reference: [u8; 32], amount: u64) -> Result<()> {
        require!(amount > 0, DepositError::ZeroAmount);
        ctx.accounts.receipt.amount = amount;
        token_interface::burn(
            CpiContext::new(
                ctx.accounts.token_program.to_account_info(),
                Burn {
                    mint: ctx.accounts.mint.to_account_info(),
                    from: ctx.accounts.source.to_account_info(),
                    authority: ctx.accounts.customer.to_account_info(),
                },
            ),
            amount,
        )?;
        emit!(Redeemed { reference, amount });
        Ok(())
    }
}

#[account]
#[derive(InitSpace)]
pub struct Config {
    pub bank: Pubkey,
    pub bump: u8,
}

#[account]
#[derive(InitSpace)]
pub struct Receipt {
    pub amount: u64,
}

#[derive(Accounts)]
pub struct Initialize<'info> {
    #[account(init, payer = payer, space = 8 + Config::INIT_SPACE, seeds = [b"config"], bump)]
    pub config: Account<'info, Config>,
    #[account(mut)]
    pub payer: Signer<'info>,
    pub system_program: Program<'info, System>,
}

#[derive(Accounts)]
#[instruction(reference: [u8; 32])]
pub struct MintDeposit<'info> {
    #[account(seeds = [b"config"], bump = config.bump, has_one = bank @ DepositError::NotTheBank)]
    pub config: Account<'info, Config>,
    #[account(init, payer = bank, space = 8 + Receipt::INIT_SPACE, seeds = [b"mint", reference.as_ref()], bump)]
    pub receipt: Account<'info, Receipt>,
    #[account(mut)]
    pub mint: InterfaceAccount<'info, Mint>,
    #[account(mut, token::mint = mint, token::token_program = token_program)]
    pub destination: InterfaceAccount<'info, TokenAccount>,
    #[account(mut)]
    pub bank: Signer<'info>,
    pub token_program: Interface<'info, TokenInterface>,
    pub system_program: Program<'info, System>,
}

#[derive(Accounts)]
#[instruction(reference: [u8; 32])]
pub struct Redeem<'info> {
    #[account(init, payer = customer, space = 8 + Receipt::INIT_SPACE, seeds = [b"burn", reference.as_ref()], bump)]
    pub receipt: Account<'info, Receipt>,
    #[account(mut)]
    pub mint: InterfaceAccount<'info, Mint>,
    #[account(mut, token::mint = mint, token::authority = customer, token::token_program = token_program)]
    pub source: InterfaceAccount<'info, TokenAccount>,
    #[account(mut)]
    pub customer: Signer<'info>,
    pub token_program: Interface<'info, TokenInterface>,
    pub system_program: Program<'info, System>,
}

#[event]
pub struct Minted {
    pub reference: [u8; 32],
    pub amount: u64,
}

#[event]
pub struct Redeemed {
    pub reference: [u8; 32],
    pub amount: u64,
}

#[error_code]
pub enum DepositError {
    #[msg("Amount must be more than zero")]
    ZeroAmount,
    #[msg("Only the bank may mint")]
    NotTheBank,
}
