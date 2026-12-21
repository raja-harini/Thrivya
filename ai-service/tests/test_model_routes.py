"""Regression tests for model registry route registration."""


def test_model_registry_route_is_registered():
    from main import app

    matching_routes = [
        route for route in app.routes
        if getattr(route, "path", None) == "/v1/models"
    ]

    assert len(matching_routes) == 1
    assert "GET" in matching_routes[0].methods
