package com.volya.vpn.data.repository

/**
 * Thrown when the backend refuses a VPN connect with HTTP 402 (no active
 * subscription). The UI branches on this to route the user into the paywall
 * instead of showing a generic error.
 */
class SubscriptionRequiredException(message: String) : Exception(message)
