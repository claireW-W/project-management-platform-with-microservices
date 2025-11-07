import { DataProvider } from "@refinedev/core";
import axios from "axios";

export const API_URLS = {
  users: "/api/users",     // No longer need to specify domain and port
  projects: "/api/projects",
  tasks: "/api/tasks"
};

// Create axios instance
const axiosInstance = axios.create();

// Add request interceptor
axiosInstance.interceptors.request.use((config) => {
  const token = localStorage.getItem("token");
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

// Select corresponding API address and path based on resource
const getApiConfig = (resource: string, meta?: any) => {
  // Handle special case for project tasks
  if (resource.startsWith('projects/') && resource.endsWith('/tasks')) {
    const projectId = resource.split('/')[1];
    return {
      baseUrl: '',
      path: resource,
      projectId // Save projectId for building URL
    };
  }

  switch (resource) {
    case "users":
      return {
        baseUrl: '',
        path: "users"
      };
    case "projects":
      return {
        baseUrl: '',
        path: "projects"
      };
    case "tasks":
      return {
        baseUrl: '',
        path: "tasks",
        projectId: meta?.projectId // Support passing projectId
      };
    default:
      return {
        baseUrl: '',
        path: resource
      };
  }
};

export const dataProvider: DataProvider = {
  getList: async ({ resource, meta }) => {
    const { baseUrl, path, projectId } = getApiConfig(resource, meta);
    // If projectId exists, use projects/:id/tasks path
    const url = projectId
      ? `${baseUrl}/api/projects/${projectId}/tasks`
      : `${baseUrl}/api/${path}`;

    try {
      const { data } = await axiosInstance.get(url);
      return {
        data,
        total: data.length,
      };
    } catch (error) {
      console.error(`Failed to fetch ${resource} list:`, error);
      throw error;
    }
  },

  getOne: async ({ resource, id }) => {
    const { baseUrl, path } = getApiConfig(resource);
    // Special handling for users resource
    const url = resource === "users"
      ? `${baseUrl}/api/${path}/me`
      : `${baseUrl}/api/${path}/${id}`;

    console.log("URL:", url);
    try {
      const { data } = await axiosInstance.get(url);
      return {
        data,
      };
    } catch (error) {
      console.error(`Failed to fetch ${resource} with id ${id}:`, error);
      throw error;
    }
  },

  create: async ({ resource, variables }) => {
    const { baseUrl, path } = getApiConfig(resource);
    const url = `${baseUrl}/api/${path}`;
    try {
      console.log("Before create", resource)
      console.log("url: ", url);
      const { data } = await axiosInstance.post(url, variables);
      console.log("After create", resource)
      return {
        data,
      };
    } catch (error) {
      console.error(`Failed to create ${resource}:`, error);
      throw error;
    }
  },

  update: async ({ resource, id, variables, meta }) => {
    const { baseUrl, path } = getApiConfig(resource, meta);
    const url = resource === "users"
      ? `${baseUrl}/api/${path}`
      : `${baseUrl}/api/${path}/${id}`;

    try {
      const { data } = await axiosInstance.put(url, variables);
      return {
        data: {
          ...meta?.previousData,
          ...data,
        },
      };
    } catch (error) {
      console.error(`Failed to update ${resource} with id ${id}:`, error);
      throw error;
    }
  },

  deleteOne: async ({ resource, id }) => {
    const { baseUrl, path } = getApiConfig(resource);
    // Special handling for users resource
    const url = resource === "users"
      ? `${baseUrl}/api/${path}`  // Delete user doesn't need id, as it's obtained from token
      : `${baseUrl}/api/${path}/${id}`;
    try {
      const { data } = await axiosInstance.delete(url);
      return {
        data,
      };
    } catch (error) {
      console.error(`Failed to delete ${resource} with id ${id}:`, error);
      throw error;
    }
  },

  getApiUrl: () => {
    return API_URLS.users;
  },
};
